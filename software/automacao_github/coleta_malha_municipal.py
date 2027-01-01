# -*- coding: utf-8 -*-
"""Baixa a matéria-prima do mapa do aplicativo: limites municipais e rios.

O mapa do aplicativo é desenhado no celular, sem internet, e tudo o que ele
mostra vai dentro dele. Este script busca o que pesquisa/dados não tem e grava
em software/aplicativo_mobile/mapa/:

  municipios_<UF>.geojson  limites dos municípios do estado, da API de malhas do
                           IBGE na qualidade mínima (a dos contornos estaduais
                           que a API e o painel já usam), com o código e o nome
                           de cada um e coordenadas de 3 casas (cerca de 100 m)
  rios_<UF>.geojson        principais rios de Mato Grosso, Maranhão, Tocantins e
                           Rondônia, do Natural Earth (10 m, domínio público), a
                           fonte de rios_para.json (gera_rios_para.py), cortados
                           no limite do estado. O do Pará é o de pesquisa/dados.

Quem monta os arquivos do aplicativo é gera_mapa_offline.py, que não usa rede.

Os nomes saem do mesmo conjunto aberto das sedes (kelvins/municipios-brasileiros,
derivado do IBGE), para o mapa dizer também o nome de quem não tem soja na base.

A malha muda raríssimo: utilitário sob demanda, pelo workflow
malha-municipal.yml, com a saída versionada.

Uso:   python software/automacao_github/coleta_malha_municipal.py [--so malha|nomes|rios] [PA MT MA TO RO]
"""
from __future__ import annotations

import argparse
import csv
import io
import json
import math
import sys
import time
from pathlib import Path

import requests

RAIZ = Path(__file__).resolve().parents[2]
SAIDA = RAIZ / "software" / "aplicativo_mobile" / "mapa"
ESTADOS = {"PA": 15, "MT": 51, "MA": 21, "TO": 17, "RO": 11}
URL_MALHA = ("https://servicodados.ibge.gov.br/api/v3/malhas/estados/{uf}"
             "?formato=application/vnd.geo+json&qualidade=minima&intrarregiao=municipio")
URL_NOMES = "https://raw.githubusercontent.com/kelvins/municipios-brasileiros/main/csv/municipios.csv"
URL_RIOS = ("https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/"
            "geojson/ne_10m_rivers_lake_centerlines.geojson")
MIN_GRAUS = 0.4  # o mesmo corte de gera_rios_para.py: trecho menor que isso só polui


def arredonda(x, casas=3):
    if isinstance(x, (list, tuple)):
        return [arredonda(v, casas) for v in x]
    return round(x, casas) if isinstance(x, float) else x


def baixa(url: str, tentativas: int = 8, espera_s: int = 30) -> requests.Response:
    """A API de malhas do IBGE oscila: vale insistir antes de desistir."""
    for i in range(1, tentativas + 1):
        try:
            r = requests.get(url, timeout=(20, 120))
            r.raise_for_status()
            return r
        except requests.RequestException as erro:
            print(f"  {url[:70]}…: {type(erro).__name__} ({i}/{tentativas})", flush=True)
            if i == tentativas:
                raise
            time.sleep(espera_s)
    raise RuntimeError("sem resposta")


def arquivo_municipios(uf: str) -> Path:
    return SAIDA / f"municipios_{uf}.geojson"


def arquivo_rios(uf: str) -> Path:
    return SAIDA / f"rios_{uf}.geojson"


def grava(destino: Path, fc: dict) -> None:
    destino.parent.mkdir(parents=True, exist_ok=True)
    destino.write_text(json.dumps(fc, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{destino.name}: {len(fc['features'])} feições, {destino.stat().st_size} bytes", flush=True)


# ── limites e nomes ──────────────────────────────────────────────────────────
def malha(uf: str) -> None:
    """Só o código e a geometria, em ordem de código, para a saída não mudar sem motivo."""
    feats = []
    for f in baixa(URL_MALHA.format(uf=ESTADOS[uf])).json()["features"]:
        g = f["geometry"]
        feats.append({"type": "Feature", "properties": {"cod_ibge7": int(f["properties"]["codarea"])},
                      "geometry": {"type": g["type"], "coordinates": arredonda(g["coordinates"])}})
    feats.sort(key=lambda f: f["properties"]["cod_ibge7"])
    grava(arquivo_municipios(uf), {"type": "FeatureCollection", "features": feats})


def nomes(ufs: list[str]) -> None:
    r = baixa(URL_NOMES)
    r.encoding = "utf-8"
    por_codigo = {int(l["codigo_ibge"]): l["nome"] for l in csv.DictReader(io.StringIO(r.text))}
    for uf in ufs:
        fc = json.loads(arquivo_municipios(uf).read_text(encoding="utf-8"))
        for f in fc["features"]:
            cod = f["properties"]["cod_ibge7"]
            if cod not in por_codigo:
                print(f"  AVISO: {cod} ({uf}) sem nome")
            f["properties"]["nome"] = por_codigo.get(cod, str(cod))
        grava(arquivo_municipios(uf), fc)


# ── rios ─────────────────────────────────────────────────────────────────────
def dentro(x: float, y: float, aneis: list[list[list[float]]]) -> bool:
    """Ponto dentro dos polígonos (par ou ímpar de cruzamentos)."""
    d = False
    for anel in aneis:
        for (x1, y1), (x2, y2) in zip(anel, anel[1:]):
            if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
                d = not d
    return d


def corta(linha: list[list[float]], eh_dentro) -> list[list[list[float]]]:
    """Os trechos da linha dentro do estado; onde ela cruza o limite, o ponto sai por bisseção."""
    trechos, atual = [], []
    anterior, estava = None, False
    for p in linha:
        esta = eh_dentro(p)
        if anterior is not None and esta != estava:
            a, b = (anterior, p) if estava else (p, anterior)  # a dentro, b fora
            for _ in range(12):
                m = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2]
                a, b = (m, b) if eh_dentro(m) else (a, m)
            if estava:
                trechos.append(atual + [a])
                atual = []
            else:
                atual = [a]
        if esta:
            atual.append(p)
        anterior, estava = p, esta
    if len(atual) > 1:
        trechos.append(atual)
    return [t for t in trechos if len(t) > 1]


def comprimento(linha: list[list[float]]) -> float:
    return sum(math.dist(a, b) for a, b in zip(linha, linha[1:]))


def rios(ufs: list[str]) -> None:
    fc = baixa(URL_RIOS).json()
    for uf in ufs:
        if uf == "PA":
            continue  # o do Pará é pesquisa/dados/rios_para.json
        munis = json.loads(arquivo_municipios(uf).read_text(encoding="utf-8"))["features"]
        aneis, caixas = [], []
        for f in munis:
            g = f["geometry"]
            pols = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
            for pol in pols:
                xs, ys = [p[0] for p in pol[0]], [p[1] for p in pol[0]]
                aneis.append(pol)
                caixas.append((min(xs), min(ys), max(xs), max(ys)))
        caixa = (min(c[0] for c in caixas), min(c[1] for c in caixas),
                 max(c[2] for c in caixas), max(c[3] for c in caixas))

        def no_estado(p) -> bool:
            x, y = p[0], p[1]
            return any(c[0] <= x <= c[2] and c[1] <= y <= c[3] and dentro(x, y, a) for a, c in zip(aneis, caixas))

        saida = []
        for f in fc["features"]:
            g = f.get("geometry")
            if not g:
                continue
            linhas = [g["coordinates"]] if g["type"] == "LineString" else g["coordinates"]
            partes = []
            for linha in linhas:
                xs, ys = [p[0] for p in linha], [p[1] for p in linha]
                if max(xs) < caixa[0] or min(xs) > caixa[2] or max(ys) < caixa[1] or min(ys) > caixa[3]:
                    continue
                partes += corta([p[:2] for p in linha], no_estado)
            if sum(map(comprimento, partes)) < MIN_GRAUS:
                continue
            saida.append({"type": "Feature", "properties": {},
                          "geometry": {"type": "MultiLineString", "coordinates": arredonda(partes)}})
        grava(arquivo_rios(uf), {"type": "FeatureCollection", "features": saida})


def main(argv: list[str]) -> int:
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("--so", choices=["malha", "nomes", "rios"], help="só uma das partes")
    p.add_argument("uf", nargs="*", help="siglas dos estados; sem nenhuma, os cinco")
    a = p.parse_args(argv)
    ufs = [u.upper() for u in a.uf] or list(ESTADOS)
    if a.so in (None, "malha"):
        for uf in ufs:
            malha(uf)
    if a.so in (None, "malha", "nomes"):  # a malha nova vem sem os nomes
        nomes(ufs)
    if a.so in (None, "rios"):
        rios(ufs)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
