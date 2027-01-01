"""Só leitura: tenta abrir uma edição por app e a descarta. Mostra só sim ou não, por número."""
import json
import os

from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError

APPS = ["com.agrointeligencia.app"] + ["com.engsoft7." + n for n in
                                       ("rebanho", "calagem", "roca", "nr31", "camerafacil", "gpspontos")]
cred = service_account.Credentials.from_service_account_info(
    json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"]), scopes=["https://www.googleapis.com/auth/androidpublisher"])
api = build("androidpublisher", "v3", credentials=cred, cache_discovery=False)
for n, app in enumerate(APPS):
    try:
        edicao = api.edits().insert(packageName=app, body={}).execute()["id"]
        api.edits().delete(packageName=app, editId=edicao).execute()
        print(f"RESULTADO {n}: sim")
    except HttpError as e:
        print(f"RESULTADO {n}: não ({e.resp.status})")
