# -*- coding: utf-8 -*-
"""Testes do dólar do Banco Central e da ausência de Chicago nas respostas.

Rode com:  python -m pytest software -q
"""
import re
import sys
from datetime import date
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent))

import requests

import mercado  # noqa: E402

# Resposta real do serviço, lida em 23/12/2026.
RESPOSTA = {"value": [
    {"cotacaoCompra": 5.6629, "cotacaoVenda": 5.6635, "dataHoraCotacao": "2026-12-22 13:11:21.128598"},
    {"cotacaoCompra": 5.6753, "cotacaoVenda": 5.6759, "dataHoraCotacao": "2026-12-21 13:03:25.727464"},
    {"cotacaoCompra": 5.6801, "cotacaoVenda": 5.6807, "dataHoraCotacao": "2026-12-18 13:04:25.465995"}]}


@pytest.fixture(autouse=True)
def sem_cache():
    mercado._cache.clear()
    yield
    mercado._cache.clear()


def test_le_o_boletim_mais_recente_com_data_e_credito():
    d = mercado.le_ptax(RESPOSTA)
    assert (d["valor"], d["data"], d["hora"]) == (5.6635, "2026-12-22", "13:11")
    assert "Banco Central" in d["fonte"]


def test_a_ordem_da_resposta_nao_importa():
    assert mercado.le_ptax({"value": RESPOSTA["value"][::-1]})["data"] == "2026-12-22"


@pytest.mark.parametrize("resposta", [
    {}, None, {"value": []}, {"value": [{"cotacaoVenda": None, "dataHoraCotacao": "2026-12-22 13:11:21"}]},
    {"value": [{"cotacaoVenda": 0, "dataHoraCotacao": "2026-12-22 13:11:21"}]}])
def test_sem_boletim_valido_nao_inventa_dolar(resposta):
    assert mercado.le_ptax(resposta) is None


class _Resposta:
    def raise_for_status(self):
        pass

    def json(self):
        return RESPOSTA


def test_pede_ao_banco_central_e_se_identifica(monkeypatch):
    pedido = {}

    def get(url, headers=None, params=None, **k):
        pedido.update(url=url, headers=headers, params=params)
        return _Resposta()

    monkeypatch.setattr(mercado.requests, "get", get)
    mercado._baixa(date(2026, 12, 23))
    assert pedido["url"].startswith("https://olinda.bcb.gov.br/")
    # O endereço como sai pela rede: com "+" no lugar do espaço, o Banco Central
    # responde 400 (foi assim na primeira publicação, em 26/12/2026).
    enviado = requests.Request("GET", pedido["url"], params=pedido["params"]).prepare().url
    assert "@i='12-13-2026'&@f='12-23-2026'" in enviado
    assert "$orderby=dataHoraCotacao%20desc" in enviado and "+" not in enviado
    assert "Mozilla" not in pedido["headers"]["User-Agent"]


def test_guarda_a_leitura_e_nao_repete_o_pedido(monkeypatch):
    pedidos = []
    monkeypatch.setattr(mercado, "_baixa", lambda: pedidos.append(1) or RESPOSTA)
    assert mercado.dolar() == mercado.dolar()
    assert len(pedidos) == 1


def test_fonte_fora_do_ar_devolve_a_ultima_leitura_com_a_data_dela(monkeypatch):
    def falha():
        raise ConnectionError("sem rede")

    monkeypatch.setattr(mercado, "_baixa", falha)
    assert mercado.dolar() is None
    mercado._cache.clear()
    monkeypatch.setattr(mercado, "_baixa", lambda: RESPOSTA)
    mercado.dolar()
    mercado._cache["dolar"] = (0.0, mercado._cache["dolar"][1])
    monkeypatch.setattr(mercado, "_baixa", falha)
    assert mercado.dolar()["data"] == "2026-12-22"


def test_painel_nao_recebe_chicago():
    import financas
    assert financas.get_financas("Paragominas")["soja_preco_cbot_saca"] is None


def test_o_endereco_da_agrolink_so_vai_para_o_botao():
    assert mercado.PAGINA_AGROLINK.endswith("/cotacoes/soja-em-grao-sc-60kg")


def test_nenhum_programa_do_produto_le_o_yahoo():
    """Os termos do Yahoo Finance proíbem a coleta por programa: ela não volta por engano."""
    raiz = Path(__file__).resolve().parents[2]
    arquivos = [p for pasta in ("software", ".github") for ext in ("py", "yml", "kt", "tsx")
                for p in (raiz / pasta).rglob(f"*.{ext}") if "node_modules" not in p.parts]
    assert len(arquivos) > 50
    assert [str(p.relative_to(raiz)) for p in arquivos
            if re.search(r"finance\.yahoo" + r"\.com", p.read_text(encoding="utf-8", errors="ignore"))] == []


def test_mercado_do_aplicativo_antigo_continua_respondendo(monkeypatch):
    """O app já instalado lê estes campos: vazios, e não ausentes nem com número."""
    pytest.importorskip("fastapi")
    pytest.importorskip("joblib")
    import api
    monkeypatch.setattr(mercado, "_baixa", lambda: RESPOSTA)
    r = api.get_mercado("1d", None) if api.AppState.df is not None else {
        **api.SEM_PRECO_DO_DIA, "dolar": mercado.dolar()}
    assert r["cotacao"] is None and r["para"] is None
    assert r["pracas_para"] == [] and r["pracas"] == []
    assert r["dolar"]["data"] == "2026-12-22"
