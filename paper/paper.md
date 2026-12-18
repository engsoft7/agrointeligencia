---
title: 'AgroInteligência: an open, error-disclosing decision-support platform for soybean production in the Brazilian Amazon frontier'
tags:
  - Python
  - Kotlin
  - TypeScript
  - FastAPI
  - Android
  - digital agriculture
  - soybean
  - remote sensing
  - machine learning
  - Amazon
authors:
  - name: Maycon Lima dos Santos
    orcid: 0009-0005-9424-6048
    affiliation: 1
affiliations:
  - name: Graduate Program in Applied Computing (PPCA), Federal University of Pará, Tucuruí, Brazil
    index: 1
date: 13 December 2026
bibliography: paper.bib
---

# Summary

Soybean farmers and extension technicians at the Amazon agricultural frontier
make season decisions with information that is scattered, late or expressed in
the wrong units: official municipal yields appear more than a year after
harvest, prices are quoted in Chicago while the grain is sold in local markets,
and spraying depends on hourly weather conditions that a daily forecast does
not show. AgroInteligência gathers these pieces in one open tool. It is made of
a Python web API, a React web dashboard, a complementary Streamlit dashboard
and a native Android app, all built only on public data: municipal agricultural
statistics, satellite vegetation indices, rainfall and reanalysis climate
data, land-cover maps, weather forecasts and official warnings. The app works
offline in the field, asks for no account and keeps the user's entries and
photos on the phone. Its distinctive design rule is that every number shown to
the user carries the error measured for it against an independent reference.

# Statement of need

Machine-learning yield forecasting for soybean in Brazil is well documented for
the South and Centre-West [@richetti2018; @schwalbert2020; @vonbloh2023], but
these studies usually end at an error metric and rarely become software that a
farmer or technician can use. At the Amazon frontier the gap is wider:
persistent cloud cover degrades the optical signal and the official statistics
rest on sparse field sampling. AgroInteligência addresses three needs of this
setting: (i) a single place where yield estimates, local price estimates,
spraying windows and in-field yield components can be consulted; (ii) open,
reproducible code and data, so that researchers can audit and rerun every
number; and (iii) operation with weak connectivity and without collecting
personal data, in line with Brazil's data protection law [@lgpd2018].

The target audience is twofold. Agronomists, extension technicians and farmers
use the dashboards and the app. Researchers in digital agriculture use the API,
the data-collection scripts and the analysis pipeline, which reproduce the
results of the associated master's dissertation and of the short paper that
first described the tool [@santos2026ndae]. The software is archived with a
persistent identifier [@santos2026zenodo].

# State of the field

Existing open tools cover parts of this problem. Google Earth Engine
[@gorelick2017] is the de facto platform for extracting vegetation and climate
indices, and AgroInteligência uses it for data collection, but it is a
programming environment, not a decision tool. Crop-modelling frameworks focus on
process-based simulation and require field-level inputs (soil profiles,
management records) that are unavailable for most municipalities at the
frontier. Commercial farm-management platforms offer dashboards and price
feeds, but they are closed, require accounts and do not disclose the error of
their estimates. Published yield-forecasting studies for Brazil
[@schwalbert2020; @vonbloh2023] release models or data, not end-user software.

We chose to build rather than contribute because no existing project combines
the three constraints above: public data only, explicit error disclosure for
every estimate, and offline-first mobile use without personal data. Where a
mature component exists, it is reused instead of reimplemented: scikit-learn
and XGBoost for the yield models [@pedregosa2011; @chen2016], a density-map
counting approach [@lempitsky2010] on a MobileNetV3 backbone [@howard2019] for
pod counting, and FAO-56 wind-profile corrections [@allen1998] for spraying
conditions.

# Software design

The repository is organised in two layers that share data and code. The
research layer (`pesquisa/`) holds numbered collection and analysis scripts that
download the public sources, extract satellite indices only over the annual
soybean pixels of the MapBiomas land-cover map [@mapbiomas2025] and train and
validate the models. Its outputs are versioned JSON and CSV files, so that every
figure quoted in the dissertation and articles can be traced to the script and
file that produced it.

The product layer (`software/`) consumes those files. A FastAPI service exposes
the estimates through a documented REST interface (municipalities, yield
forecasts, market prices, planting calendar, warnings and scenario simulation);
the React dashboard and the Streamlit dashboard read the same endpoints; and the
Android app, written in Kotlin with Jetpack Compose, caches the last responses
for offline use and runs the pod-counting model on the device. Three trade-offs
shaped this design:

1. **Public data over accuracy from private data.** Restricting inputs to
   public sources (IBGE, MODIS, CHIRPS, ERA5-Land, MapBiomas, INMET,
   Open-Meteo) limits accuracy but makes every result reproducible by third
   parties [@didan2021; @funk2015; @munozsabater2021].
2. **Error disclosure as a feature.** Each module is validated against an
   independent reference (historical municipal mean, observed local prices,
   automatic weather stations, manual pod counts), and the measured error is
   shown next to the estimate instead of being hidden.
3. **Offline-first and private by default.** Field functions run without
   internet, no user account exists, and the location sent for weather
   forecasts is rounded to about 1 km.

Automation is part of the design: GitHub Actions workflows refresh price and
weather data, rebuild state-level datasets, run the Python and Android test
suites, audit traceability between articles and repository files, and publish
releases, each of which is archived on Zenodo.

# Research impact statement

AgroInteligência is the technical product of a professional master's
programme and underpins its dissertation, which compares machine-learning
models for municipal soybean yield prediction at national scale and in Pará.
The platform and the validation of each module were presented at the V
International Symposium of NDAE [@santos2026ndae]. That evaluation showed
modules at different maturity levels: the 2025 state production projection was
within 2.0% of the official figure and the estimated local price reduced the
error of the converted Chicago quote by 40%, whereas municipal yield estimates
did not beat the historical mean, a limitation traced to repeated values in the
official series [@schreiber1996]. Applying the same protocol to neighbouring
Amazon states produced significant gains in Maranhão and Mato Grosso, which
shows that the pipeline is reusable beyond its original case study.

The software is in public use: the web dashboard and API are online, and the
Android app is distributed on Google Play. All analysis results are
reproducible from the repository, and the automated test suites run on every
push and pull request.

# AI usage disclosure

Generative AI was used extensively in this project. The tool was Claude
(Anthropic), used through Claude Code with the Claude Opus 5, Opus 5.5,
Fable 5 and Fable 5.2 models between July and December 2026. It was applied to
code generation and refactoring in all components (API, dashboards, Android
app, data-collection and analysis scripts, GitHub Actions workflows), to test
scaffolding, to documentation, and to drafting and editing this paper. The git
history records this use: commits authored by Claude, or carrying a
`Co-authored-by: Claude` trailer, are identified as such.

The author defined the research problem, the choice of public data sources,
the validation protocol and the error-disclosure principle, and made the
architectural and design decisions described above. All AI-generated code and
text were reviewed, modified where necessary and validated by the author, who
checked the reported results by rerunning the repository scripts and takes full
responsibility for the content. AI was not used in communication with editors
or reviewers.

# Acknowledgements

The author thanks the Graduate Program in Applied Computing (PPCA) and the NDAE
of the Federal University of Pará for supporting this work. This work received
no specific funding.

# References
