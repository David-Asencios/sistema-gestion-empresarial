import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import auditar_java as audit

P = {"name": "org.example:lib", "version": "1.0", "scopes": ["compile"]}


class ControlOsvTests(unittest.TestCase):
    def test_unifica_paquete_y_conserva_ambitos(self):
        node = {"groupId": "org.example", "artifactId": "lib", "version": "1.0"}
        tree = {"children": [dict(node, scope="compile"), dict(node, scope="test")]}
        self.assertEqual(audit.inventario(tree), [dict(P, scopes=["compile", "test"])])

    def test_rechaza_inventario_vacio_incompleto_o_interno(self):
        for tree in ({}, {"children": [{}]}, {"children": [{
                "groupId": "com.gestioncomercial", "artifactId": "privado", "version": "1"}]}):
            with self.subTest(tree=tree), self.assertRaises(ValueError):
                audit.inventario(tree)

    def test_respuesta_vacia_valida_sin_avisos(self):
        self.assertEqual(audit.auditar([P], lambda q: {"results": [{}]}), [])

    def test_respuesta_incompleta_no_equivale_a_limpia(self):
        for response in ({}, {"results": []}, {"results": [{"error": "unavailable"}]},
                         {"results": [{"vulns": [{}]}]}, {"results": [{"next_page_token": 0}]}):
            with self.subTest(response=response), self.assertRaises(ValueError):
                audit.auditar([P], lambda q: response)

    def test_pagina_solo_paquetes_pendientes_y_deduplica_avisos(self):
        calls = []
        def send(queries):
            calls.append(queries)
            if len(calls) == 1:
                return {"results": [{"vulns": [{"id": "GHSA-test-1"}], "next_page_token": "next"}, {}]}
            return {"results": [{"vulns": [{"id": "GHSA-test-1"}, {"id": "GHSA-test-2"}]}]}
        result = audit.auditar([P, dict(P, name="org.example:otro")], send)
        self.assertEqual(len(result), 2)
        self.assertEqual(len(calls[1]), 1)
        self.assertEqual(calls[1][0]["page_token"], "next")

    def test_rechaza_token_repetido(self):
        with self.assertRaises(ValueError):
            audit.auditar([P], lambda q: {"results": [{"next_page_token": "loop"}]})

    def test_divide_inventario_en_lotes(self):
        calls = []
        def send(queries):
            calls.append(len(queries))
            return {"results": [{} for _ in queries]}
        audit.auditar([dict(P, name=f"org.example:lib{i}") for i in range(205)], send)
        self.assertEqual(calls, [100, 100, 5])

    def test_salida_bloquea_avisos_y_fallo_de_red(self):
        tree = {"children": [{"groupId": "org.example", "artifactId": "lib", "version": "1.0"}]}
        with tempfile.TemporaryDirectory() as tmp:
            source = Path(tmp) / "tree.json"
            output = Path(tmp) / "report.json"
            source.write_text(json.dumps(tree), encoding="utf-8")
            for findings, code, status in (([], 0, "clean"), ([{"id": "GHSA-test-1"}], 1, "findings")):
                with patch.object(audit, "auditar", return_value=findings):
                    self.assertEqual(audit.main(["--tree", str(source), "--output", str(output)]), code)
                    self.assertEqual(json.loads(output.read_text(encoding="utf-8"))["status"], status)
            with patch.object(audit, "auditar", side_effect=RuntimeError("Sin red")):
                self.assertEqual(audit.main(["--tree", str(source), "--output", str(output)]), 2)
                self.assertEqual(json.loads(output.read_text(encoding="utf-8"))["status"], "error")


if __name__ == "__main__":
    unittest.main()
