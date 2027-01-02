# -*- coding: utf-8 -*-
"""O mapa que vai dentro do aplicativo acompanha pesquisa/dados.

Sem isto, uma safra nova entraria na API e o mapa do aplicativo, que não usa
internet, seguiria com a velha até alguém notar.
"""
import json
import re
import sys
from pathlib import Path

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))

import gera_mapa_offline as gm  # noqa: E402


def test_arquivos_do_aplicativo_estao_em_dia():
    atrasados = [d.name for d, texto in gm.arquivos().items()
                 if not d.exists() or d.read_text(encoding="utf-8") != texto]
    assert not atrasados, (f"{atrasados} diferente(s) de pesquisa/dados; rode: "
                           "python software/automacao_github/gera_mapa_offline.py")


def test_le_a_base_com_as_mesmas_exigencias_do_modelo():
    # model.carregar() descarta o registro sem as FEATURES ou sem o alvo. Lido
    # do texto: importar o módulo exigiria o scikit-learn.
    fonte = (gm.RAIZ / "software" / "dashboard_web" / "model.py").read_text(encoding="utf-8")
    features = set(re.findall(r'"(\w+)"', re.search(r"FEATURES = \[(.*?)\]", fonte, re.S).group(1)))
    alvo = re.search(r'ALVO = "(\w+)"', fonte).group(1)
    assert features - {"balanco_hidrico"} | {alvo} == set(gm.EXIGIDAS)


def test_cada_divisa_uma_vez_e_os_aneis_voltam_iguais():
    for uf in gm.E.ESTADOS:
        fc = json.loads((gm.MALHA / f"municipios_{uf}.geojson").read_text(encoding="utf-8"))
        aneis = {}
        for f in fc["features"]:
            g = f["geometry"]
            pols = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
            aneis[f["properties"]["cod_ibge7"]] = [a for p in pols for a in map(gm._inteiros, p) if len(a) > 3]
        arcos, refs = gm.topologia(aneis)
        usos = {}
        for cod, listas in refs.items():
            for original, anel in zip(aneis[cod], listas):
                pts = []
                for r in anel:
                    usos[r if r >= 0 else ~r] = usos.get(r if r >= 0 else ~r, 0) + 1
                    arco = arcos[r] if r >= 0 else arcos[~r][::-1]
                    assert not pts or pts[-1] == arco[0], (uf, cod)
                    pts += arco if not pts else arco[1:]
                assert pts[0] == pts[-1] and set(pts) == set(original) and len(pts) == len(original), (uf, cod)
        # Divisa entre dois municípios, ou contorno do estado: nunca de três.
        assert set(usos.values()) <= {1, 2}, uf
        assert len(usos) == len(arcos), uf


def test_polilinha_no_formato_do_google():
    # O exemplo da documentação do formato, aqui na precisão de 5 casas dele.
    pontos = [(-12020000, 3850000), (-12095000, 4070000), (-12645300, 4325200)]
    assert gm.polilinha(pontos) == "_p~iF~ps|U_ulLnnqC_mqNvxq`@"


def test_area_repetida_nao_vira_area_da_safra():
    ha = {(1, 2023): 10.0, (1, 2024): 12.0, (1, 2025): 12.0, (2, 2023): 5.0, (2, 2024): 7.0, (2, 2025): 7.0}
    assert gm.ultima_area_mapeada(ha, 2025) == 2024
    ha[2, 2025] = 8.0  # saiu a máscara nova: a área passa a ser a da própria safra
    assert gm.ultima_area_mapeada(ha, 2025) == 2025


def test_cabe_no_celular():
    """Os dois arquivos juntos, comprimidos como vão no pacote, ficam abaixo de 200 KB."""
    import zlib
    assert sum(len(zlib.compress(d.read_bytes(), 9)) for d in (gm.LIMITES, gm.SAFRAS)) < 200_000
