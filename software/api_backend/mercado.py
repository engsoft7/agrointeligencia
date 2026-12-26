# -*- coding: utf-8 -*-
"""O dólar do dia para a tela Mercado do aplicativo e para os painéis.

Fonte: Banco Central do Brasil, PTAX, pela API pública de dados abertos
(serviço Olinda), sob a licença ODbL, que permite mostrar o dado com o crédito
da fonte. O boletim de fechamento sai uma vez por dia útil, no começo da tarde;
no fim de semana e nos feriados vale o último publicado, com a data à vista.

Até 23/12/2026 este módulo lia no Yahoo Finance o dólar e a soja em Chicago
(CBOT) e montava velas em reais. Os termos do Yahoo não permitem coleta por
programa nem redistribuição, e o dado é da bolsa (CME), que licencia a
exibição. As velas saíram; o aplicativo e os painéis abrem a página de uma
fonte que publica a cotação.

Na mesma data saiu precos_para.py, que copiava as cotações diárias e as médias
mensais da Agrolink: os termos do site não permitem republicar o conteúdo, nem
de graça. No lugar há um botão para a página dela, e o preço que o produto
mostra é o semanal da CONAB (precos_conab.py). Se a Agrolink autorizar, o
leitor volta do histórico do git: último commit com ele, b769a9e.

PERIODOS continua porque o aplicativo já instalado
manda ?periodo= em /api/mercado, e a resposta dele segue a mesma, sem cotação.
"""
import threading
import time
from datetime import date, datetime, timedelta

import requests

FONTE = "Banco Central do Brasil, PTAX (venda)"
PAGINA = "https://www.bcb.gov.br/estabilidadefinanceira/historicocotacoes"
URL = ("https://olinda.bcb.gov.br/olinda/servico/PTAX/versao/v1/odata/"
       "CotacaoDolarPeriodo(dataInicial=@i,dataFinalCotacao=@f)")
# O programa se identifica pelo nome, e não como um navegador.
CABECALHOS = {"User-Agent": "AgroInteligencia (+https://github.com/engsoft7/agrointeligencia)",
              "Accept": "application/json"}
# Onde o usuário vê Chicago: só o endereço da página, nenhum número copiado.
PAGINA_CHICAGO = "https://www.noticiasagricolas.com.br/cotacoes/soja/soja-bolsa-de-chicago-cme-group"
# A cotação do dia em cada praça, na página da Agrolink (o estado se escolhe lá).
# A do histórico por estado só tem a média do mês.
PAGINA_AGROLINK = "https://www.agrolink.com.br/cotacoes/soja-em-grao-sc-60kg"
PERIODOS = ("1d", "5d", "1mo", "6mo")
# Carnaval e fim de ano juntam feriados e fim de semana: dez dias alcançam o
# último boletim em qualquer época.
DIAS_DE_BUSCA = 10
VALIDADE_S = 3600
# Com a fonte fora do ar, espera antes de perguntar de novo.
ESPERA_APOS_FALHA_S = 300
_cache, _trava = {}, threading.Lock()


def le_ptax(resposta: dict) -> dict | None:
    """O boletim mais recente da resposta do Banco Central, ou None sem boletim válido."""
    boletins = []
    for b in (resposta or {}).get("value") or []:
        try:
            quando = datetime.fromisoformat(b["dataHoraCotacao"])
            valor = float(b["cotacaoVenda"])
        except (KeyError, TypeError, ValueError):
            continue
        if valor > 0:
            boletins.append((quando, valor))
    if not boletins:
        return None
    quando, valor = max(boletins)
    return {"valor": round(valor, 4), "data": quando.date().isoformat(),
            "hora": quando.strftime("%H:%M"), "fonte": FONTE, "url": PAGINA}


def _baixa(hoje: date | None = None) -> dict:
    hoje = hoje or date.today()
    inicio = hoje - timedelta(days=DIAS_DE_BUSCA)
    # O endereço vai montado aqui, e não por params=: o requests troca o espaço
    # do $orderby por "+", e o Banco Central responde 400 a isso.
    consulta = (f"@i='{inicio:%m-%d-%Y}'&@f='{hoje:%m-%d-%Y}'"
                "&$orderby=dataHoraCotacao%20desc&$top=1&$format=json")
    r = requests.get(f"{URL}?{consulta}", headers=CABECALHOS, timeout=15)
    r.raise_for_status()
    return r.json()


def dolar() -> dict | None:
    """O último dólar PTAX publicado, com uma hora de cache.

    Quando a fonte falha, devolve a última leitura boa, com a data dela; sem
    nenhuma, None, e a tela omite a linha em vez de mostrar um número inventado.
    """
    with _trava:
        lido_em, valor = _cache.get("dolar", (0.0, None))
        if time.time() - lido_em < (VALIDADE_S if _cache.get("ok") else ESPERA_APOS_FALHA_S):
            return valor
        try:
            novo = le_ptax(_baixa())
        except Exception as e:  # rede, formato, limite de requisições
            print(f"[mercado] dólar indisponível: {type(e).__name__}: {e}", flush=True)
            novo = None
        _cache["ok"] = novo is not None
        _cache["dolar"] = (time.time(), novo or valor)
        return novo or valor
