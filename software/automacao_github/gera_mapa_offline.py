# -*- coding: utf-8 -*-
"""Monta os arquivos do mapa que o aplicativo leva dentro dele.

Até a 2.12.0 a aba Mapa abria uma página do servidor e, sem internet, mostrava
só um aviso. Agora o aplicativo desenha o mapa no celular (Mapa.kt), com dois
arquivos em assets/mapa/:

  limites.json  a geometria, que não muda de uma safra para outra: limites
                municipais do IBGE e rios (coleta_malha_municipal.py)
  safras.json   o que muda quando sai safra nova: por município, a sede, a
                produtividade do IBGE e a área de soja do MapBiomas a cada safra

Os números saem de pesquisa/dados, os mesmos arquivos que a API lê:

  kg  produtividade (kg/ha) da PAM/IBGE, a série oficial inteira (pam_soja_*.csv)
  ha  área de soja mapeada no satélite (soy_area_ha da base do modelo); "-" na
      safra em que a máscara do MapBiomas não achou soja no município. A última
      safra com área própria vai em "ultima_area"

O mapa do servidor (api.py, /api/mapa/render) faz a média das cinco últimas
safras da base do modelo: as que têm "ha" aqui. Para o aplicativo mostrar
exatamente os mesmos números, este script grava também a conta do servidor,
município por município, em app/src/test/resources/mapa_servidor.json. O teste da
API (test_mapa_offline.py) confere esse arquivo com a página que ela devolve de
verdade, e o do aplicativo (MapaCalculoTest.kt), com o que ele calcula.

Rode de novo sempre que pesquisa/dados mudar; atualiza-dados.yml e
confere-safra-nova.yml já rodam, e test_gera_mapa_offline.py reprova se os
arquivos do aplicativo ficarem para trás.

Uso:   python software/automacao_github/gera_mapa_offline.py            grava
       python software/automacao_github/gera_mapa_offline.py --confere  só confere (sai 1 se diferir)
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

import pandas as pd

RAIZ = Path(__file__).resolve().parents[2]
DADOS = RAIZ / "pesquisa" / "dados"
APLICATIVO = RAIZ / "software" / "aplicativo_mobile"
MALHA = APLICATIVO / "mapa"
LIMITES = APLICATIVO / "app" / "src" / "main" / "assets" / "mapa" / "limites.json"
SAFRAS = APLICATIVO / "app" / "src" / "main" / "assets" / "mapa" / "safras.json"
REFERENCIA = APLICATIVO / "app" / "src" / "test" / "resources" / "mapa_servidor.json"

sys.path.insert(0, str(RAIZ / "software" / "api_backend"))
import estados as E  # noqa: E402  (só a biblioteca padrão)

FORMATO = 1          # sobe se o aplicativo antigo deixar de entender o arquivo
PRIMEIRA_SAFRA = 2001  # a primeira da base do modelo, e a primeira com área
ESCALA = 1000        # 3 casas decimais, cerca de 100 m: a precisão da malha
# As colunas que model.carregar() exige preenchidas; conferidas em
# test_gera_mapa_offline.py, sem importar o scikit-learn.
EXIGIDAS = ["NDVI_mean", "NDVI_max", "EVI_mean", "EVI_max", "precip_total", "etp_total",
            "temp_mean", "temp_max", "srad_mean", "rendimento_kg_ha"]
VIRIDIS = ["#440154", "#3b528b", "#21918c", "#5ec962", "#fde725"]  # a escala de api.py


# ── geometria ────────────────────────────────────────────────────────────────
def polilinha(pontos: list[tuple[int, int]]) -> str:
    """Os pontos no "encoded polyline" do Google: diferenças em base 64, com texto simples."""
    saida, ax, ay = [], 0, 0
    for x, y in pontos:
        for d in (y - ay, x - ax):  # latitude antes, como no formato original
            v = ~(d << 1) if d < 0 else d << 1
            while v >= 0x20:
                saida.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            saida.append(chr(v + 63))
        ax, ay = x, y
    return "".join(saida)


def _inteiros(anel) -> list[tuple[int, int]]:
    """O anel em milésimos de grau, sem pontos repetidos em seguida; fechado."""
    pts = []
    for p in anel:
        q = (round(p[0] * ESCALA), round(p[1] * ESCALA))
        if not pts or pts[-1] != q:
            pts.append(q)
    if pts[0] != pts[-1]:
        pts.append(pts[0])
    return pts


def topologia(aneis_por_municipio: dict[int, list[list[tuple[int, int]]]]):
    """Cada divisa uma vez só: os arcos, e os anéis de cada município como listas de arcos.

    Dois vizinhos repetem a mesma divisa no GeoJSON. Aqui ela vira um arco
    guardado uma vez; n é o arco n no sentido em que foi guardado, e ~n (-n-1),
    o mesmo arco ao contrário, como no TopoJSON. Além de cortar o arquivo pela
    metade, o arco usado uma vez só é o contorno do estado.
    """
    vizinhos: dict[tuple[int, int], set] = {}
    for aneis in aneis_por_municipio.values():
        for anel in aneis:
            volta = anel[:-1]
            n = len(volta)
            for i, p in enumerate(volta):
                vizinhos.setdefault(p, set()).add(frozenset((volta[i - 1], volta[(i + 1) % n])))
    encontro = {p for p, v in vizinhos.items() if len(v) > 1}

    arcos: list[list[tuple[int, int]]] = []
    indice: dict[tuple, int] = {}

    def guarda(arco: list[tuple[int, int]]) -> int:
        chave = tuple(arco)
        if chave in indice:
            return indice[chave]
        inverso = chave[::-1]
        if inverso in indice:
            return ~indice[inverso]
        indice[chave] = len(arcos)
        arcos.append(arco)
        return indice[chave]

    saida = {}
    for cod, aneis in aneis_por_municipio.items():
        refs_dos_aneis = []
        for anel in aneis:
            volta = anel[:-1]
            cortes = [i for i, p in enumerate(volta) if p in encontro]
            if not cortes:
                # Ilha ou anel sem vizinho: começa no menor ponto, para os dois
                # lados de um município dentro do outro darem o mesmo arco.
                i = min(range(len(volta)), key=lambda k: volta[k])
                refs_dos_aneis.append([guarda(volta[i:] + volta[:i] + [volta[i]])])
                continue
            volta = volta[cortes[0]:] + volta[:cortes[0]]
            cortes = [c - cortes[0] for c in cortes] + [len(volta)]
            volta.append(volta[0])
            refs_dos_aneis.append([guarda(volta[a:b + 1]) for a, b in zip(cortes, cortes[1:])])
        saida[cod] = refs_dos_aneis
    return arcos, saida


def _linhas(fc: dict) -> list[list[tuple[int, int]]]:
    linhas = []
    for f in fc["features"]:
        g = f["geometry"]
        for linha in ([g["coordinates"]] if g["type"] == "LineString" else g["coordinates"]):
            pts = []
            for p in linha:
                q = (round(p[0] * ESCALA), round(p[1] * ESCALA))
                if not pts or pts[-1] != q:
                    pts.append(q)
            if len(pts) > 1:
                linhas.append(pts)
    return linhas


def limites() -> dict:
    ufs = {}
    for uf, e in E.ESTADOS.items():
        fc = json.loads((MALHA / f"municipios_{uf}.geojson").read_text(encoding="utf-8"))
        aneis, nomes, sedes = {}, {}, E.sedes(e)  # o nome da base, onde há ("Pau D'Arco")
        for f in fc["features"]:
            cod, g = f["properties"]["cod_ibge7"], f["geometry"]
            pols = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
            # Anéis de dentro (um município cercado por outro) entram na mesma
            # lista: o desenho usa a regra par ou ímpar.
            aneis[cod] = [a for pol in pols for a in map(_inteiros, pol) if len(a) > 3]
            nomes[cod] = sedes[cod][0] if cod in sedes else f["properties"]["nome"]
        arcos, refs = topologia(aneis)
        rios = e.rios if e.rios else MALHA / f"rios_{uf}.geojson"
        ufs[uf] = {
            "arcos": [polilinha(a) for a in arcos],
            "municipios": [{"c": cod, "n": nomes[cod], "a": refs[cod]} for cod in sorted(refs)],
            "rios": [polilinha(l) for l in _linhas(json.loads(rios.read_text(encoding="utf-8")))],
        }
    return {"formato": FORMATO, "estados": ufs}


# ── safras ───────────────────────────────────────────────────────────────────
def base_do_modelo(e: "E.Estado") -> pd.DataFrame:
    """A base como a API a lê (model.carregar): sem registro com variável faltando."""
    return pd.read_csv(e.base).dropna(subset=EXIGIDAS)


def _area(v: float) -> str:
    return f"{v:.1f}".removesuffix(".0")


def ultima_area_mapeada(ha: dict[tuple[int, int], float], ultima: int) -> int:
    """A última safra com área própria.

    O MapBiomas sai depois da PAM: a base repete na safra mais nova a máscara do
    ano anterior (em 2025, a de 2024, igual em todos os municípios, a menos do
    arredondamento da coleta). Como área daquele ano, o aplicativo mostraria um
    número que ninguém mediu.
    """
    while True:
        pares = [(v, ha[c, a - 1]) for (c, a), v in ha.items() if a == ultima and (c, a - 1) in ha]
        if not pares or any(abs(x - y) > max(0.1, 0.001 * y) for x, y in pares):
            return ultima
        ultima -= 1


def safras() -> dict:
    ufs = {}
    for uf, e in E.ESTADOS.items():
        base = base_do_modelo(e)
        ultima_da_base = int(base["ano"].max())
        pam = pd.read_csv(e.pam)
        pam = pam[pam["rendimento_kg_ha"] > 0]
        ultima = max(ultima_da_base, int(pam["ano"].max()))
        anos = range(PRIMEIRA_SAFRA, ultima + 1)
        kg = {(int(c), int(a)): float(v) for c, a, v in
              pam[["cod_ibge7", "ano", "rendimento_kg_ha"]].itertuples(index=False)}
        # A base do modelo é parte da série oficial; se divergirem, vale a base,
        # que é de onde o servidor tira o mapa.
        kg |= {(int(c), int(a)): float(v) for c, a, v in
               base[["cod_ibge7", "ano", "rendimento_kg_ha"]].itertuples(index=False)}
        ha = {(int(c), int(a)): float(v) for c, a, v in
              base[["cod_ibge7", "ano", "soy_area_ha"]].itertuples(index=False)}
        sedes = E.sedes(e)
        munis = []
        for cod in sorted(int(c) for c in base["cod_ibge7"].unique()):
            if cod not in sedes:
                raise SystemExit(f"{uf}: {cod} sem sede em {e.municipios.name}")
            nome, lat, lon = sedes[cod]
            munis.append({
                "c": cod, "n": nome, "lat": lat, "lon": lon,
                "kg": " ".join(f"{kg[cod, a]:g}" if (cod, a) in kg else "-" for a in anos),
                "ha": " ".join(_area(ha[cod, a]) if (cod, a) in ha else "-" for a in anos),
            })
        ufs[uf] = {"primeira": PRIMEIRA_SAFRA, "ultima": ultima, "ultima_da_base": ultima_da_base,
                   "ultima_area": ultima_area_mapeada(ha, ultima_da_base), "municipios": munis}
    return {"formato": FORMATO, "estados": ufs}


# ── a conta do servidor ──────────────────────────────────────────────────────
def _cor(valor: float, minimo: float, maximo: float) -> str:
    """branca.colormap.LinearColormap com a escala de api.py: interpola entre cinco cores."""
    cores = [tuple(int(c[i:i + 2], 16) / 255 for i in (1, 3, 5)) for c in VIRIDIS]
    indices = [minimo + (maximo - minimo) * i / (len(cores) - 1) for i in range(len(cores))]
    if valor <= indices[0]:
        rgb = cores[0]
    elif valor >= indices[-1]:
        rgb = cores[-1]
    else:
        i = next(k for k, x in enumerate(indices) if x > valor)
        p = (valor - indices[i - 1]) / (indices[i] - indices[i - 1])
        rgb = tuple((1 - p) * a + p * b for a, b in zip(cores[i - 1], cores[i]))
    return "#" + "".join(f"{int(c * 255.9999):02x}" for c in rgb)


def referencia() -> dict:
    """O que /api/mapa/render mostra de cada município: média de produtividade e área, círculo e cor."""
    ufs = {}
    for uf, e in E.ESTADOS.items():
        base = base_do_modelo(e)
        recente = base[base["ano"] >= int(base["ano"].max()) - 4]
        agg = recente.groupby("cod_ibge7").agg(area=("soy_area_ha", "mean"), rend=("rendimento_kg_ha", "mean"))
        sedes = E.sedes(e)
        rmin, rmax, amax = float(agg["rend"].min()), float(agg["rend"].max()), float(agg["area"].max())
        ufs[uf] = {
            "legenda": [int(rmin), int((rmin + rmax) / 2), int(rmax)],
            "municipios": [{"c": int(cod), "lat": sedes[int(cod)][1], "lon": sedes[int(cod)][2],
                            "kg": round(float(l.rend), 4), "ha": round(float(l.area), 4),
                            "raio": round(3 + 10 * math.sqrt(l.area / amax), 4), "cor": _cor(l.rend, rmin, rmax)}
                           for cod, l in agg.sort_index().iterrows()],
        }
    return ufs


# ── saída ────────────────────────────────────────────────────────────────────
def _texto(obj: dict) -> str:
    """Um município por linha: o diff de uma safra nova mostra quem mudou."""
    t = json.dumps(obj, ensure_ascii=False, separators=(",", ":"))
    return t.replace('{"c":', '\n{"c":').replace('"arcos":[', '\n"arcos":[\n').replace('"rios":[', '\n"rios":[\n') + "\n"


def arquivos() -> dict[Path, str]:
    return {LIMITES: _texto(limites()), SAFRAS: _texto(safras()), REFERENCIA: _texto(referencia())}


def main(argv: list[str]) -> int:
    diferentes = []
    for destino, texto in arquivos().items():
        igual = destino.exists() and destino.read_text(encoding="utf-8") == texto
        if not igual:
            diferentes.append(destino)
            if "--confere" not in argv:
                destino.parent.mkdir(parents=True, exist_ok=True)
                destino.write_text(texto, encoding="utf-8")
        print(f"{destino.relative_to(RAIZ)}: {len(texto.encode())} bytes, {'igual' if igual else 'diferente'}")
    if "--confere" in argv and diferentes:
        print("O mapa do aplicativo está diferente de pesquisa/dados. "
              "Rode: python software/automacao_github/gera_mapa_offline.py")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
