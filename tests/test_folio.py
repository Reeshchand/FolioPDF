import base64
import hashlib
import http.client
import json
from pathlib import Path
import re
import os
import threading
import unittest
from unittest.mock import patch
from xml.etree import ElementTree

import LocalAI

ROOT = Path(__file__).resolve().parents[1]


class OfflineApp(unittest.TestCase):
    def test_bundle(self):
        html = (ROOT / 'FolioPDF.html').read_text(encoding='utf-8')
        scripts = re.findall(r'<script>(.*?)</script>', html, re.S)
        self.assertEqual(len(scripts), 9)
        policy = html.splitlines()[4]
        for script in scripts:
            digest = base64.b64encode(hashlib.sha256(script.encode()).digest()).decode()
            self.assertIn(f"'sha256-{digest}'", policy)
        resources = json.loads(html.split('id="resources">')[1].split('</script>')[0])
        self.assertEqual(base64.b64decode(resources['notices']),
                         (ROOT / 'THIRD_PARTY_NOTICES.txt').read_bytes())

    def test_android_permissions(self):
        manifest = ElementTree.parse(ROOT / 'android/app/src/main/AndroidManifest.xml')
        permissions = [node.attrib['{http://schemas.android.com/apk/res/android}name']
                       for node in manifest.findall('uses-permission')]
        self.assertEqual(permissions, ['android.permission.INTERNET'])
        for ext in ('js', 'css'):
            self.assertIn((ROOT / 'web' / ('reader.' + ext)).read_text(encoding='utf-8'),
                          LocalAI.HTML.decode('utf-8'))


class SummaryService(unittest.TestCase):
    def setUp(self):
        self.server = LocalAI.serve()
        self.addCleanup(self.server.server_close)
        worker = threading.Thread(target=self.server.serve_forever, daemon=True)
        worker.start()
        self.addCleanup(worker.join)
        self.addCleanup(self.server.shutdown)
        self.headers = {'Content-Type': 'application/json', 'X-Folio': 'local',
                        'Origin': 'http://' + self.server.authority}

    def request(self, method, path, **headers):
        client = http.client.HTTPConnection(self.server.authority, timeout=5)
        try:
            body = json.dumps(dict(summary='Example sentence.', focus='', n=4))
            client.request(method, path, body, self.headers | headers)
            response = client.getresponse()
            return response.status, response.read()
        finally:
            client.close()

    @patch('LocalAI.generate', return_value='Example [1]')
    def test_session_and_origin(self, generate):
        self.assertEqual(self.request('GET', '/')[0], 404)
        self.assertEqual(self.request('GET', LocalAI.BASE), (200, LocalAI.HTML))
        path = LocalAI.BASE + 'summarize'
        self.assertEqual(self.request('POST', path, Origin='https://example.org')[0], 403)
        self.assertEqual(self.request('POST', path, Host='example.org')[0], 403)
        self.assertEqual(self.request('POST', '/summarize')[0], 403)
        generate.assert_not_called()
        status, data = self.request('POST', path)
        self.assertEqual(status, 200)
        self.assertEqual(json.loads(data)['text'], 'Example [1]')
        generate.assert_called_once_with('Example sentence.', '', 4)

    @patch.dict(os.environ, {'GEMINI_API_KEY': ''})
    def test_key_required(self):
        self.assertEqual(self.request('POST', LocalAI.BASE + 'gemini')[0], 428)
        self.assertEqual(self.request('POST', LocalAI.BASE + 'gemini', Origin='https://example.org')[0], 403)

    @patch.dict(os.environ, {'GEMINI_API_KEY': 'test-only'})
    @patch('LocalAI.http.client.HTTPSConnection')
    def test_gemini_text_transport(self, connection):
        response = connection.return_value.getresponse.return_value
        response.status = 200
        response.read.return_value = b'{"candidates":[{"content":{"parts":[{"text":"Sample [p. 2]"}]}}]}'
        body = {"systemInstruction":{"parts":[{"text":"Answer using the source"}]},
                "contents":[{"parts":[{"text":"Example content"}]}]}
        result = LocalAI.gemini(body)
        self.assertEqual(result, (200, response.read.return_value))
        method, route, data, headers = connection.return_value.request.call_args.args
        self.assertEqual(method, 'POST')
        self.assertTrue(route.endswith(':generateContent'))
        self.assertEqual(headers['x-goog-api-key'], 'test-only')
        self.assertNotIn(b'test-only', data)
        self.assertIn(b'Example content', data)
        for status in [400, 401, 403, 429, 503]:
            response.status = status
            self.assertEqual(LocalAI.gemini(body), (status, b''))
