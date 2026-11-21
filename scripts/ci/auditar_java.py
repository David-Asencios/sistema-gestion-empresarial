"""Control OSV: salida 0 limpia, 1 con avisos, 2 si no pudo completarse."""
import argparse
import json
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import URLError
from urllib.request import Request, urlopen

API = "https://api.osv.dev/v1/querybatch"


def inventario(arbol):
    paquetes = {}
    def visitar(nodo, raiz=False):
        if not isinstance(nodo, dict) or not isinstance(nodo.get("children", []), list):
            raise ValueError("Árbol Maven inválido")
        if not raiz:
            datos = [nodo.get(k) for k in ("groupId", "artifactId", "version")]
            if any(not isinstance(v, str) or not v.strip() for v in datos):
                raise ValueError("Dependencia sin coordenadas o versión")
            grupo, artefacto, version = datos
            nombre = grupo + ":" + artefacto
            if grupo.startswith("com.gestioncomercial"):
                raise ValueError("Revisar dependencia interna antes de enviar sus coordenadas a OSV")
            clave = (nombre, version)
            paquetes.setdefault(clave, set()).add(nodo.get("scope", ""))
        for hijo in nodo.get("children", []):
            visitar(hijo)
    visitar(arbol, True)
    if not paquetes:
        raise ValueError("Inventario vacío: no puede declararse limpio")
    return [{"name": n, "version": v, "scopes": sorted(s)}
            for (n, v), s in sorted(paquetes.items())]


def solicitar(consultas):
    datos = json.dumps({"queries": consultas}).encode("utf-8")
    ultimo = None
    for intento in range(3):
        try:
            req = Request(API, data=datos, headers={
                "Content-Type": "application/json", "User-Agent": "incovec-ci-osv"})
            with urlopen(req, timeout=25) as respuesta:
                return json.load(respuesta)
        except (URLError, TimeoutError, OSError) as ex:
            ultimo = ex
            if intento < 2:
                time.sleep(intento + 1)
    raise RuntimeError("No se pudo consultar OSV; el control no está limpio") from ultimo


def auditar(paquetes, enviar=solicitar):
    encontrados = [set() for _ in paquetes]
    for inicio in range(0, len(paquetes), 100):
        pendientes = [(i, None) for i in range(inicio, min(inicio + 100, len(paquetes)))]
        vistos = set()
        while pendientes:
            consultas = []
            for i, token in pendientes:
                p = paquetes[i]
                q = {"package": {"ecosystem": "Maven", "name": p["name"]}, "version": p["version"]}
                if token:
                    q["page_token"] = token
                consultas.append(q)
            respuesta = enviar(consultas)
            resultados = respuesta.get("results") if isinstance(respuesta, dict) else None
            if not isinstance(resultados, list) or len(resultados) != len(pendientes):
                raise ValueError("Respuesta OSV incompleta o inválida")
            siguientes = []
            for (i, _), resultado in zip(pendientes, resultados):
                if not isinstance(resultado, dict) or "error" in resultado:
                    raise ValueError("OSV devolvió un error de consulta")
                avisos = resultado.get("vulns", [])
                if not isinstance(avisos, list):
                    raise ValueError("Lista de avisos inválida")
                for aviso in avisos:
                    id_aviso = aviso.get("id") if isinstance(aviso, dict) else None
                    if not isinstance(id_aviso, str) or not re.fullmatch(r"[A-Za-z0-9._-]+", id_aviso):
                        raise ValueError("Aviso OSV sin identificador válido")
                    encontrados[i].add(id_aviso)
                token = resultado.get("next_page_token")
                if token is not None and not isinstance(token, str):
                    raise ValueError("Token OSV inválido")
                if token:
                    if not isinstance(token, str) or (i, token) in vistos or len(vistos) >= 10000:
                        raise ValueError("Paginación OSV inválida o repetida")
                    vistos.add((i, token))
                    siguientes.append((i, token))
            pendientes = siguientes
    return [{"package": paquetes[i], "id": aviso, "url": "https://osv.dev/vulnerability/" + aviso}
            for i, avisos in enumerate(encontrados) for aviso in sorted(avisos)]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tree", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args(argv)
    reporte = {"fecha_utc": datetime.now(timezone.utc).isoformat(), "status": "error"}
    codigo = 2
    try:
        paquetes = inventario(json.loads(args.tree.read_text(encoding="utf-8-sig")))
        reporte["packages"] = paquetes
        reporte["findings"] = auditar(paquetes)
        reporte["status"] = "findings" if reporte["findings"] else "clean"
        codigo = 1 if reporte["findings"] else 0
        print(json.dumps({"packages": len(paquetes), "findings": len(reporte["findings"]),
                          "status": reporte["status"]}))
        for aviso in reporte["findings"]:
            print(json.dumps(aviso, ensure_ascii=True))
    except (ValueError, RuntimeError, OSError, KeyError) as ex:
        reporte["error"] = str(ex)
        print("No se completó el control OSV: " + str(ex), file=sys.stderr)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(reporte, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return codigo


if __name__ == "__main__":
    sys.exit(main())
