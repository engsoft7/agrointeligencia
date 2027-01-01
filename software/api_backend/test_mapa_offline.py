"""O mapa do aplicativo mostra os números do mapa do servidor, município por município.

Desde o aplicativo que abre o mapa sem internet, os dois são desenhados em
lugares diferentes: a página de /api/mapa/render, que as versões antigas ainda
usam, e o aplicativo, com os dados que leva dentro dele. Aqui a página de
verdade é lida círculo por círculo e comparada com mapa_servidor.json, que o
teste do aplicativo (MapaCalculoTest.kt) compara com as contas dele.

Precisa da API inteira (folium, scikit-learn): fica de fora onde ela não está
instalada, como os outros testes que a sobem.
"""
import json
import re
import time
from pathlib import Path

import pytest

import estados

APLICATIVO = Path(__file__).resolve().parents[1] / "aplicativo_mobile" / "app" / "src"
REFERENCIA = json.loads((APLICATIVO / "test" / "resources" / "mapa_servidor.json").read_text(encoding="utf-8"))
SAFRAS = json.loads((APLICATIVO / "main" / "assets" / "mapa" / "safras.json").read_text(encoding="utf-8"))["estados"]


@pytest.fixture(scope="module")
def cliente():
    pytest.importorskip("fastapi")
    pytest.importorskip("sklearn")
    pytest.importorskip("folium")
    import requests
    from fastapi.testclient import TestClient

    original = requests.get
    requests.get = lambda *a, **k: (_ for _ in ()).throw(requests.ConnectionError("sem rede no teste"))
    import api
    with TestClient(api.app) as c:
        for _ in range(300):
            if all(e["carregado"] for e in c.get("/api/estados").json()["estados"]):
                break
            time.sleep(1)
        yield c
    requests.get = original


CIRCULO = re.compile(r"L\.circleMarker\(\s*\[(?P<lat>[-\d.]+), (?P<lon>[-\d.]+)\],\s*(?P<opcoes>\{.*?\})\s*\)", re.S)


def circulos(html: str) -> dict[tuple[float, float], dict]:
    achados = {}
    for m in CIRCULO.finditer(html):
        # O folium deixa uma vírgula depois da última opção, que o JSON não aceita.
        achados[float(m["lat"]), float(m["lon"])] = json.loads(re.sub(r",\s*\}", "}", m["opcoes"]))
    return achados


@pytest.mark.parametrize("uf", list(estados.ESTADOS))
def test_mesmos_numeros_municipio_por_municipio(cliente, uf):
    r = cliente.get("/api/mapa/render", params={"uf": uf, "theme": "light"})
    assert r.status_code == 200
    pagina = circulos(r.text)
    esperado = REFERENCIA[uf]["municipios"]
    assert len(pagina) == len(esperado) > 30
    for e in esperado:
        c = pagina[e["lat"], e["lon"]]
        assert c["radius"] == pytest.approx(e["raio"], abs=1e-4), e["c"]
        assert c["fillColor"][:7] == e["cor"], e["c"]
    minimo, meio, maximo = REFERENCIA[uf]["legenda"]
    assert [int(x) for x in re.findall(r"<span>(\d+)</span>", r.text)] == [minimo, meio, maximo]


@pytest.mark.parametrize("uf", list(estados.ESTADOS))
def test_media_de_cada_municipio_na_base_do_servidor(cliente, uf):
    import api
    df = api.AppState.estados[uf].df
    recente = df[df["ano"] >= int(df["ano"].max()) - 4]
    medias = recente.groupby("cod_ibge7").agg(kg=("rendimento_kg_ha", "mean"), ha=("soy_area_ha", "mean"))
    esperado = {e["c"]: e for e in REFERENCIA[uf]["municipios"]}
    assert set(map(int, medias.index)) == set(esperado)
    for cod, l in medias.iterrows():
        assert l.kg == pytest.approx(esperado[int(cod)]["kg"], abs=1e-3)
        assert l.ha == pytest.approx(esperado[int(cod)]["ha"], abs=1e-3)


@pytest.mark.parametrize("uf", list(estados.ESTADOS))
def test_mesmos_nomes_sedes_e_safras_que_a_api(cliente, uf):
    """O botão "Ver a previsão" manda à API o nome que veio com o mapa: tem de ser o dela."""
    dados = cliente.get("/api/municipios", params={"uf": uf, "com_sedes": True}).json()
    no_mapa = {m["n"]: (m["c"], m["lat"], m["lon"]) for m in SAFRAS[uf]["municipios"]}
    assert sorted(no_mapa) == sorted(dados["municipios"])
    assert no_mapa == {s["nome"]: (s["cod_ibge7"], s["latitude"], s["longitude"]) for s in dados["sedes"]}
    # E a série do IBGE é a do Histórico, no município com mais safras de cada estado.
    m = max(SAFRAS[uf]["municipios"], key=lambda m: len(m["kg"].replace("-", "").split()))
    historico = cliente.get(f"/api/previsao/{m['n']}", params={"uf": uf}).json()["historico"]
    oficial = {h["ano"]: h["rendimento_real"] for h in historico if h["rendimento_real"] > 0 and h["ano"] >= 2001}
    assert oficial == {SAFRAS[uf]["primeira"] + i: float(v) for i, v in enumerate(m["kg"].split()) if v != "-"}
