# -*- coding: utf-8 -*-
"""Baixa os limites municipais dos cinco estados do produto (malha do IBGE).

O mapa do aplicativo é desenhado no celular, sem internet, e os limites dos
municípios vão dentro dele. Este script só busca a matéria-prima: a API de
malhas do IBGE, na qualidade mínima (a dos contornos estaduais que a API e o
painel já usam), um GeoJSON por estado em software/aplicativo_mobile/mapa/, com
o código IBGE de cada município e coordenadas de 3 casas (cerca de 100 m).
Quem monta o arquivo do aplicativo é gera_mapa_offline.py, que não usa rede.

Os rios dos outros estados, que pesquisa/dados não tem, vêm do Natural Earth
(10 m, domínio público), a mesma fonte de rios_para.json (gera_rios_para.py).

A malha muda raríssimo: utilitário sob demanda, pelo workflow
malha-municipal.yml, com a saída versionada.

Uso:   python software/automacao_github/coleta_malha_municipal.py [PA MT MA TO RO]
"""
from __future__ import annotations

import json
import sys
import time
from pathlib import Path

import requests

RAIZ = Path(__file__).resolve().parents[2]
SAIDA = RAIZ / "software" / "aplicativo_mobile" / "mapa"
ESTADOS = {"PA": 15, "MT": 51, "MA": 21, "TO": 17, "RO": 11}
URL_MALHA = ("https://servicodados.ibge.gov.br/api/v3/malhas/estados/{uf}"
             "?formato=application/vnd.geo+json&qualidade=minima&intrarregiao=municipio")


def arredonda(x, casas=3):
    if isinstance(x, list):
        return [arredonda(v, casas) for v in x]
    return round(x, casas) if isinstance(x, float) else x


def baixa(url: str, tentativas: int = 8, espera_s: int = 30) -> dict:
    """A API de malhas do IBGE oscila: vale insistir antes de desistir."""
    for i in range(1, tentativas + 1):
        try:
            r = requests.get(url, timeout=(20, 120))
            r.raise_for_status()
            return r.json()
        except (requests.RequestException, ValueError) as erro:
            print(f"  {url[:70]}…: {type(erro).__name__} ({i}/{tentativas})", flush=True)
            if i == tentativas:
                raise
            time.sleep(espera_s)
    raise RuntimeError("sem resposta")


def compacta(fc: dict) -> dict:
    """Só o código e a geometria, em ordem de código, para a saída não mudar sem motivo."""
    feats = []
    for f in fc["features"]:
        cod = int(f["properties"]["codarea"])
        g = f["geometry"]
        feats.append({"type": "Feature", "properties": {"cod_ibge7": cod},
                      "geometry": {"type": g["type"], "coordinates": arredonda(g["coordinates"])}})
    feats.sort(key=lambda f: f["properties"]["cod_ibge7"])
    return {"type": "FeatureCollection", "features": feats}


def main(pedidos: list[str]) -> int:
    SAIDA.mkdir(parents=True, exist_ok=True)
    falhas = 0
    for uf in pedidos or list(ESTADOS):
        try:
            fc = compacta(baixa(URL_MALHA.format(uf=ESTADOS[uf])))
        except Exception as erro:  # um estado que falha não impede os outros
            print(f"{uf}: sem a malha ({type(erro).__name__}: {erro})", flush=True)
            falhas += 1
            continue
        destino = SAIDA / f"municipios_{uf}.geojson"
        destino.write_text(json.dumps(fc, separators=(",", ":")) + "\n", encoding="utf-8")
        print(f"{uf}: {len(fc['features'])} municípios, {destino.stat().st_size} bytes", flush=True)
    return 1 if falhas else 0


if __name__ == "__main__":
    sys.exit(main([a.upper() for a in sys.argv[1:]]))
