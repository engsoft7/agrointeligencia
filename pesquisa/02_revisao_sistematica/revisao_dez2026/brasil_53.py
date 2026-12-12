# -*- coding: utf-8 -*-
"""
Estudos do Brasil entre os 53 da seleção original (dissertação, slides da defesa
e artigo do ERAMIA).

- País de 47 dos 53: coluna `pais` de leitura_integral_48.csv (texto completo).
- País dos 6 que ficaram fora da leitura integral: FORA_DA_LEITURA, abaixo, com
  a fonte de cada um. Para os 5 lidos só pelo resumo, confere em
  estudos_triados.csv que o resumo traz o trecho citado e não menciona o Brasil.

Separa os 53 em só do Brasil, com o Brasil entre vários países e sem o Brasil, e
compara com o bloco brasil_53 de resultados.json. Sai com erro se algo não
conferir.

Uso:  python brasil_53.py            # confere
      python brasil_53.py --gravar   # grava o bloco em resultados.json
"""
import csv
import json
import os
import sys

AQUI = os.path.dirname(os.path.abspath(__file__))
REVISAO = os.path.dirname(AQUI)
CODIFICACAO_53 = os.path.join(REVISAO, 'codificacao_53_estudos.csv')
TRIADOS = os.path.join(REVISAO, 'estudos_triados.csv')
LEITURA = os.path.join(AQUI, 'leitura_integral_48.csv')
RESULTADOS = os.path.join(AQUI, 'resultados.json')

BANDEIRA = '10.4025/actasciagron.v46i1.67040'
# Os 6 dos 53 que não estão na leitura integral (saíram do conjunto do NDAE antes
# dela): país e de onde ele vem. `trecho` é o que o resumo em estudos_triados.csv
# tem de trazer; None quando o país vem de outra fonte.
FORA_DA_LEITURA = {
    BANDEIRA: {
        'pais': 'Brasil',
        'fonte': 'texto completo (PDF no Google Drive do autor): "experimental area of the '
                 'Universidade Federal de Viçosa (UFV) in Viçosa, Minas Gerais State, Brazil"',
        'trecho': None,
    },
    '10.3390/rs13132555': {
        'pais': 'não informado no resumo',
        'fonte': 'resumo; os autores são da University of Guelph, no Canadá (afiliação no Crossref)',
        'trecho': None,
    },
    '10.3389/fpls.2022.1096619': {
        'pais': 'não informado no resumo',
        'fonte': 'resumo',
        'trecho': None,
    },
    '10.1109/icot54518.2021.9680618': {
        'pais': 'não informado no resumo',
        'fonte': 'resumo; modela só milho',
        'trecho': None,
    },
    '10.1051/e3sconf/202130901162': {
        'pais': 'EUA',
        'fonte': 'resumo; modela só milho',
        'trecho': '13 different states in United States',
    },
    '10.61463/ijset.icmmsa-2023.101': {
        'pais': 'Índia',
        'fonte': 'resumo',
        'trecho': 'Pantnagar, Uttarakhand',
    },
}
# Local de cada estudo só do Brasil, conferido nas notas da leitura integral (e,
# para Bandeira et al., no texto completo).
REGIAO_BRASIL = {
    '10.1117/1.jrs.12.026029': 'Paraná',
    '10.4025/actasciagron.v40i1.35250': 'Goiás',
    '10.1002/agj2.20729': 'MATOPIBA',
    '10.1002/jsfa.11713': 'MATOPIBA',
    '10.1590/1413-7054202347002423': 'Paraná',
    '10.18011/bioeng.2024.v18.1211': 'Paraná',
    BANDEIRA: 'Minas Gerais',
}
CERRADO = {'Goiás', 'MATOPIBA'}


def ler(caminho):
    with open(caminho, encoding='utf-8-sig', newline='') as f:
        return list(csv.DictReader(f))


def medir():
    falhas = []
    estudos = ler(CODIFICACAO_53)
    if len(estudos) != 53:
        falhas.append(f'codificacao_53_estudos.csv tem {len(estudos)} estudos, não 53')
    leitura = {r['doi'].lower(): r for r in ler(LEITURA)}
    resumos = {r['doi'].lower(): r['abstract'] for r in ler(TRIADOS)}

    so_brasil, com_outros, fontes = [], [], {'leitura integral': 0, 'fora da leitura': 0}
    for e in estudos:
        doi = e['doi'].lower()
        if doi in leitura:
            pais, codigo = leitura[doi]['pais'], leitura[doi]['codigo']
            fontes['leitura integral'] += 1
        elif doi in FORA_DA_LEITURA:
            pais, codigo = FORA_DA_LEITURA[doi]['pais'], None
            fontes['fora da leitura'] += 1
            trecho = FORA_DA_LEITURA[doi]['trecho']
            if doi != BANDEIRA:
                resumo = resumos.get(doi, '')
                if not resumo:
                    falhas.append(f'{doi}: sem resumo em estudos_triados.csv')
                if 'brazil' in resumo.lower() or 'brasil' in resumo.lower():
                    falhas.append(f'{doi}: o resumo menciona o Brasil')
                if trecho and trecho not in resumo:
                    falhas.append(f'{doi}: o resumo não traz {trecho!r}')
        else:
            falhas.append(f'{doi}: sem país (nem na leitura integral nem em FORA_DA_LEITURA)')
            continue
        partes = {p.strip() for p in pais.split(';')}
        if partes == {'Brasil'}:
            so_brasil.append({'doi': doi, 'codigo_leitura': codigo,
                              'regiao': REGIAO_BRASIL.get(doi)})
        elif 'Brasil' in pais:
            com_outros.append({'doi': doi, 'codigo_leitura': codigo, 'pais': pais})

    dois_53 = {e['doi'].lower() for e in estudos}
    sobra = set(FORA_DA_LEITURA) - (dois_53 - set(leitura))
    if sobra:
        falhas.append(f'FORA_DA_LEITURA tem DOIs que estão na leitura ou fora dos 53: {sorted(sobra)}')
    if {s['doi'] for s in so_brasil} != set(REGIAO_BRASIL):
        falhas.append('os estudos só do Brasil não são os de REGIAO_BRASIL')

    regioes = {}
    for s in so_brasil:
        regioes[s['regiao']] = regioes.get(s['regiao'], 0) + 1
    medidas = {
        'n_estudos': len(estudos),
        'fonte_do_pais': fontes,
        'so_brasil': len(so_brasil),
        'so_brasil_percentual': round(100 * len(so_brasil) / len(estudos), 1),
        'brasil_com_outros_paises': len(com_outros),
        'com_o_brasil_entre_os_paises': len(so_brasil) + len(com_outros),
        'regioes_dos_estudos_so_do_brasil': dict(sorted(regioes.items())),
        'so_brasil_no_parana_ou_no_cerrado': sum(
            s['regiao'] == 'Paraná' or s['regiao'] in CERRADO for s in so_brasil),
        'estudos_so_do_brasil': sorted(so_brasil, key=lambda s: s['doi']),
        'estudos_com_o_brasil_e_outros_paises': sorted(com_outros, key=lambda s: s['doi']),
    }
    return medidas, falhas


def main():
    medidas, falhas = medir()
    print(json.dumps(medidas, ensure_ascii=False, indent=1))
    with open(RESULTADOS, encoding='utf-8') as f:
        res = json.load(f)
    if '--gravar' in sys.argv and 'brasil_53' not in res:
        # Acrescenta o bloco no fim do arquivo sem reformatar o que já está lá.
        bloco = dict({'quando': '12 de dezembro de 2026', 'script': 'brasil_53.py'}, **medidas)
        with open(RESULTADOS, encoding='utf-8') as f:
            texto = f.read().rstrip()
        corpo = json.dumps(bloco, ensure_ascii=False, indent=2).replace('\n', '\n  ')
        texto = texto[:-1].rstrip() + ',\n  "brasil_53": ' + corpo + '\n}\n'
        with open(RESULTADOS, 'w', encoding='utf-8') as f:
            f.write(texto)
        res = json.loads(texto)
        print('\nbloco brasil_53 gravado em resultados.json')
    bloco = res.get('brasil_53')
    if bloco is None:
        falhas.append('resultados.json ainda não tem o bloco brasil_53')
    else:
        falhas += [f'{k}: calculado {v!r}, resultados.json diz {bloco.get(k)!r}'
                   for k, v in medidas.items() if bloco.get(k) != v]
    if falhas:
        print('\nNÃO CONFERE:\n- ' + '\n- '.join(falhas))
        sys.exit(1)
    print('\nOK: os estudos do Brasil entre os 53 conferem com resultados.json.')


if __name__ == '__main__':
    main()
