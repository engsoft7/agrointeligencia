"""A estimativa de uma safra passada é a da validação, fora da amostra.

O histórico do aplicativo mostra, para cada safra, o observado, o estimado e o
erro típico do modelo. O erro típico é o MAE da validação que deixa um ano de
fora; o estimado era o do modelo treinado com a própria safra e o clima médio
do município, uma reta que nada tinha a ver com aquele erro. Agora as duas
coisas saem da mesma conta, e as métricas não mudam.
"""
from pathlib import Path
import sys

import numpy as np
import pytest

# O job pytest do CI não instala o scikit-learn; o api-cache, que instala,
# roda este arquivo à parte.
pytest.importorskip("sklearn")

RAIZ = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RAIZ / "software" / "api_backend"))
sys.path.insert(0, str(RAIZ / "software" / "dashboard_web"))
import estados  # noqa: E402
import model as M  # noqa: E402


def _para():
    df = M.carregar(str(estados.estado("PA").base))
    est = M.Estimador().treinar(df)
    metricas = est.validar(df)
    return df, est, metricas


def test_safra_passada_vem_da_validacao_e_o_erro_bate_com_o_mae():
    df, est, metricas = _para()
    assert len(est.fora_da_amostra) == len(df)
    erros = []
    for _, r in df.iterrows():
        e = est.estimar(r["municipio"], int(r["ano"]))
        assert e["origem_das_variaveis"] == "clima observado na safra, modelo treinado sem ela"
        assert abs(e["estimativa_kg_ha"] - e["baseline_kg_ha"] - e["correcao_climatica_kg_ha"]) < 1e-9
        erros.append(abs(e["estimativa_kg_ha"] - float(r[M.ALVO])))
    assert abs(np.mean(erros) - metricas["mae"]) < 1e-6


def test_safra_futura_e_clima_informado_continuam_como_antes():
    df, est, _ = _para()
    municipio = df["municipio"].iloc[0]
    futura = est.estimar(municipio, int(df["ano"].max()) + 1)
    assert futura["origem_das_variaveis"] == "médias históricas do município"
    clima = df[df["municipio"] == municipio][M.FEATURES].mean().to_dict()
    informado = est.estimar(municipio, int(df["ano"].min()), clima)
    assert informado["origem_das_variaveis"] == "clima informado para a safra"


def test_estimador_gravado_antes_do_campo_ainda_estima():
    df, est, _ = _para()
    del est.fora_da_amostra
    r = df.iloc[0]
    e = est.estimar(r["municipio"], int(r["ano"]))
    assert e["origem_das_variaveis"] == "médias históricas do município"
