#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
auditoria_numeros.py

Auditoria dos números do aplicativo: o que a API em produção entrega para os
38 municípios, comparado com a fonte de cada número, lida aqui por conta
própria (sem o código da API).

  produtividade  IBGE, PAM (SIDRA, tabela 1612, variável 112, soja)
  dólar          Banco Central, PTAX do último boletim
  custo          levantamento da CONAB versionado em pesquisa/dados/conab
  avisos         INMET, avisos ativos (geocódigo do município)

Grava, em <saída>/api/, as respostas da API (o AuditoriaTest do aplicativo as
lê para conferir as telas com o código do próprio app) e, em <saída>/,
fontes.json e fontes.md com cada conferência: ok, divergente ou sem fonte.

Roda no Actions (auditoria-app.yml): o ambiente de desenvolvimento não alcança
nenhuma dessas fontes.

Uso: python software/automacao_github/auditoria_numeros.py [saída]
"""
from __future__ import annotations

import json
import os
import re
import sys
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

import requests

RAIZ = Path(__file__).resolve().parents[2]
# AUDITORIA_API aponta para outra instância, como a API da própria branch
# rodando no job (auditoria-app.yml), para conferir uma correção antes do merge.
API = (os.environ.get("AUDITORIA_API") or "https://api.engsoft7.com.br").rstrip("/")
SAIDA = Path(sys.argv[1]) if len(sys.argv) > 1 else RAIZ / "software/aplicativo_mobile/app/build/auditoria"
CABECALHO = {"User-Agent": "Mozilla/5.0 (auditoria AgroInteligencia)"}
BELEM = timezone(timedelta(hours=-3))
TEMPO_KOTLIN = RAIZ / "software/aplicativo_mobile/app/src/main/java/com/agrointeligencia/app/Tempo.kt"

conferencias: list[dict] = []


def registra(grupo, item, situacao, app=None, fonte=None, nota=""):
    conferencias.append({"grupo": grupo, "item": item, "situacao": situacao,
                         "app": app, "fonte": fonte, "nota": nota})


def pega(url, json_=True, tentativas=3, espera=90, **k):
    for i in range(tentativas):
        try:
            r = requests.get(url, headers=CABECALHO, timeout=espera, **k)
            r.raise_for_status()
            return r.json() if json_ else r.text
        except Exception as e:  # noqa: BLE001 - fonte fora do ar vira "sem fonte"
            if i == tentativas - 1:
                print(f"  falhou: {url} ({type(e).__name__}: {str(e)[:120]})", flush=True)
                return None
            time.sleep(10 * (i + 1))


def sedes() -> dict:
    """Sedes municipais do app (Tempo.kt): nome -> (lat, lon, geocódigo)."""
    t = TEMPO_KOTLIN.read_text(encoding="utf-8")
    return {n: (float(la), float(lo), g) for n, la, lo, g in
            re.findall(r'"([^"]+)" to LugarTempo\("[^"]+", (-?[\d.]+), (-?[\d.]+), "(\d{7})"\)', t)}


# ── API ──────────────────────────────────────────────────────────────────────
def api(rota):
    return pega(API + rota)


def baixa_api(municipios):
    destino = SAIDA / "api"
    destino.mkdir(parents=True, exist_ok=True)
    respostas = {"mercado": api("/api/mercado?periodo=1mo")}
    (destino / "mercado.json").write_text(json.dumps(respostas["mercado"], ensure_ascii=False), encoding="utf-8")
    for m in municipios:
        for rota in ("previsao", "financas"):
            r = api(f"/api/{rota}/{requests.utils.quote(m)}")
            respostas[(rota, m)] = r
            if r is not None:
                (destino / f"{rota}_{m}.json").write_text(json.dumps(r, ensure_ascii=False), encoding="utf-8")
    return respostas


# ── IBGE ─────────────────────────────────────────────────────────────────────
def pam_sidra(codigos):
    url = (f"https://apisidra.ibge.gov.br/values/t/1612/n6/{','.join(codigos)}"
           f"/v/112/p/all/c81/2713")
    linhas = pega(url, espera=120)
    if not linhas:
        return None
    cab = linhas[0]
    dim = {v: k[:-1] for k, v in cab.items() if k.endswith("N")}   # 'Município' -> 'D1'
    kmun = next(d for n, d in dim.items() if n.startswith("Munic"))
    kano = dim["Ano"]
    pam = {}
    for l in linhas[1:]:
        v = l["V"]
        if re.fullmatch(r"\d+(\.\d+)?", v or ""):
            pam[(l[kmun + "C"], int(l[kano + "C"]))] = float(v)
    return pam


def confere_pam(respostas, sede):
    codigos = sorted({g for _, _, g in sede.values()})
    pam = pam_sidra(codigos)
    if pam is None:
        registra("Produtividade (IBGE)", "SIDRA 1612", "sem fonte", nota="SIDRA não respondeu")
        return
    divergentes, conferidos = [], 0
    for m, (_, _, g) in sede.items():
        prev = respostas.get(("previsao", m))
        if not prev:
            continue
        for h in prev["historico"]:
            if h["rendimento_real"] <= 0:
                continue
            oficial = pam.get((g, h["ano"]))
            conferidos += 1
            if oficial is None:
                divergentes.append(f"{m} {h['ano']}: app {h['rendimento_real']:.0f}, sem valor no SIDRA")
            elif abs(oficial - h["rendimento_real"]) > 0.5:
                divergentes.append(f"{m} {h['ano']}: app {h['rendimento_real']:.0f}, IBGE {oficial:.0f}")
        # safra publicada pelo IBGE e ausente no app
        anos_app = {h["ano"] for h in prev["historico"] if h["rendimento_real"] > 0}
        for (gg, ano), v in pam.items():
            if gg == g and ano >= 2001 and ano not in anos_app and v > 0:
                divergentes.append(f"{m} {ano}: IBGE {v:.0f}, ausente no app")
    registra("Produtividade (IBGE)", f"{conferidos} safras município a município",
             "ok" if not divergentes else "divergente",
             nota=f"{len(divergentes)}: " + "; ".join(divergentes) if divergentes else "")


# ── Dólar ────────────────────────────────────────────────────────────────────
def confere_dolar(mercado):
    """O dólar da API contra a série 1 do SGS (PTAX de venda), outro serviço do Banco Central."""
    d = (mercado or {}).get("dolar")
    serie = pega("https://api.bcb.gov.br/dados/serie/bcdata.sgs.1/dados/ultimos/5?formato=json")
    if not d or not serie:
        registra("Dólar (Banco Central)", "PTAX de venda", "sem fonte", nota="API ou Banco Central sem resposta")
        return
    dia = "/".join(d["data"].split("-")[::-1])
    fonte = next((float(x["valor"]) for x in serie if x["data"] == dia), None)
    if fonte is None:
        registra("Dólar (Banco Central)", "PTAX de venda", "sem fonte", f"R$ {d['valor']:.4f} em {dia}",
                 nota="a série não tem esse dia")
        return
    registra("Dólar (Banco Central)", "PTAX de venda", "ok" if abs(d["valor"] - fonte) < 0.00005 else "divergente",
             f"R$ {d['valor']:.4f} em {dia}", f"R$ {fonte:.4f}")


# ── CONAB ────────────────────────────────────────────────────────────────────
def confere_conab(respostas, municipios):
    lev = json.loads((RAIZ / "pesquisa/dados/conab/levantamento_atual.json").read_text(encoding="utf-8"))
    comp = lev.get("custo_por_componente") or {}
    fin = next((respostas.get(("financas", m)) for m in municipios if respostas.get(("financas", m))), None)
    if not fin:
        registra("Custo e preço (CONAB)", "financas", "sem fonte", nota="API sem resposta")
        return
    pares = [("custo_ha", lev["custo_operacional_ha"]), ("soja_preco_saca", lev["preco_recebido_saca"]),
             ("custo_area_ha", comp.get("area_ha")), ("custo_transporte_saca", comp.get("transporte_saca")),
             ("taxa_cessr", comp.get("taxa_receita"))]
    for campo, esperado in pares:
        v = fin.get(campo)
        ok = v is not None and esperado is not None and abs(v - esperado) < 1e-6
        registra("Custo e preço (CONAB)", campo, "ok" if ok else "divergente", v, esperado,
                 f"levantamento {lev['levantamento']} de {lev['praca']}")
    # O levantamento versionado contra a série do portal da CONAB (CSV baixado do portal).
    serie = (RAIZ / "pesquisa/dados/conab/serie_pedro_afonso_to.csv").read_text(encoding="utf-8").splitlines()
    ult = next((l for l in serie if l.startswith(f'"{lev["levantamento"]}"')), None)
    if ult:
        c = ult.split(";")
        fixo, variavel, preco = float(c[2]), float(c[3]), float(c[4])
        registra("Custo e preço (CONAB)", "levantamento × série do portal", "ok" if abs(preco - lev["preco_recebido_saca"]) < 0.005
                 and abs((fixo + variavel) * lev["produtividade_referencia_sc_ha"] - lev["custo_operacional_ha"]) < 1 else "divergente",
                 f"R$ {lev['preco_recebido_saca']:.2f}/sc; R$ {lev['custo_operacional_ha']:.2f}/ha",
                 f"R$ {preco:.2f}/sc; ({fixo} + {variavel}) × {lev['produtividade_referencia_sc_ha']:.0f} sc")
    if None not in (fin.get("custo_area_ha"), fin.get("custo_transporte_saca"), fin.get("taxa_cessr")):
        ref = lev["produtividade_referencia_sc_ha"]
        conta = fin["custo_area_ha"] + (fin["custo_transporte_saca"] + fin["taxa_cessr"] * fin["soja_preco_saca"]) * ref
        registra("Custo e preço (CONAB)", f"componentes somam o custo da CONAB ({ref:.0f} sc/ha)",
                 "ok" if abs(conta - fin["custo_ha"]) < 1 else "divergente",
                 f"R$ {conta:.2f}", f"R$ {fin['custo_ha']:.2f}")
    iguais = {json.dumps({k: f.get(k) for k in ("custo_ha", "soja_preco_saca")}) for m in municipios
              if (f := respostas.get(("financas", m)))}
    registra("Custo e preço (CONAB)", "mesmo levantamento nos 38 municípios", "ok" if len(iguais) == 1 else "divergente",
             nota=f"{len(iguais)} combinação(ões) de custo e preço")
    meses = fin.get("defasagem_meses")
    registra("Custo e preço (CONAB)", "idade do levantamento", "ok" if meses is not None and meses <= 12 else "verificar",
             meses, lev["levantamento"], "meses desde o levantamento; o app avisa o produtor")


# ── INMET ────────────────────────────────────────────────────────────────────
def confere_avisos(sede):
    ativos = pega("https://apiprevmet3.inmet.gov.br/avisos/ativos")
    if ativos is None:
        registra("Avisos (INMET)", "avisos ativos", "sem fonte")
        return
    todos = {}
    for k in ("hoje", "futuro"):
        for a in (ativos.get(k) or []) if isinstance(ativos, dict) else []:
            if str(a.get("encerrado")).lower() != "true":
                todos.setdefault(a.get("id"), a)
    for m in ("Paragominas", "Redenção", "Santarém", "Dom Eliseu", "Novo Progresso", "Altamira"):
        lat, lon, g = sede[m]
        r = api(f"/api/avisos?lat={lat}&lon={lon}&geocode={g}")
        no_app = {str(a["id"]) for a in (r or {}).get("avisos") or []}
        pelo_geocodigo = {str(i) for i, a in todos.items() if g in (a.get("geocodes") or "").split(",")}
        falta = pelo_geocodigo - no_app
        # A API também acha o aviso pelo polígono: a mais no app é esperado; a menos, não.
        registra("Avisos (INMET)", m, "ok" if not falta else "divergente", len(no_app), len(pelo_geocodigo),
                 (f"{len(no_app - pelo_geocodigo)} a mais pelo polígono do aviso" if no_app - pelo_geocodigo else "")
                 + (f"; faltam no app: {sorted(falta)}" if falta else ""))


def main():
    SAIDA.mkdir(parents=True, exist_ok=True)
    print("acordando a API...", flush=True)
    pega(API + "/api/ping", espera=120)
    lista = (api("/api/municipios") or {}).get("municipios") or []
    sede = sedes()
    registra("Municípios", "lista da API × sedes do app", "ok" if set(lista) == set(sede) else "divergente",
             len(lista), len(sede), "; ".join(sorted(set(lista) ^ set(sede))))
    respostas = baixa_api(lista)
    faltam = [m for m in lista for r in ("previsao", "financas") if respostas.get((r, m)) is None]
    registra("API", "respostas dos 38 municípios", "ok" if not faltam else "divergente", nota="; ".join(faltam))
    confere_pam(respostas, {m: sede[m] for m in lista if m in sede})
    confere_dolar(respostas["mercado"])
    confere_conab(respostas, lista)
    confere_avisos(sede)

    agora = datetime.now(BELEM).strftime("%d/%m/%Y %H:%M")
    (SAIDA / "fontes.json").write_text(json.dumps({"em": agora, "api": API, "conferencias": conferencias},
                                                  ensure_ascii=False, indent=1), encoding="utf-8")
    linhas = [f"# Auditoria dos números: API × fontes ({agora}, horário de Belém)", "",
              f"API conferida: {API}", "",
              "| Grupo | Item | Situação | App | Fonte | Nota |", "|---|---|---|---|---|---|"]
    for c in conferencias:
        linhas.append("| " + " | ".join(str(c[k] if c[k] is not None else "") .replace("|", "/")
                                         for k in ("grupo", "item", "situacao", "app", "fonte", "nota")) + " |")
    (SAIDA / "fontes.md").write_text("\n".join(linhas) + "\n", encoding="utf-8")
    ruins = [c for c in conferencias if c["situacao"] != "ok"]
    print(f"{len(conferencias)} conferências, {len(ruins)} fora do ok", flush=True)
    for c in ruins:
        print(" ", c["grupo"], "|", c["item"], "|", c["situacao"], "|", c["nota"][:200], flush=True)


if __name__ == "__main__":
    main()
