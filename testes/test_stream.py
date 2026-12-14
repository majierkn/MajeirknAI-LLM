import io
import unittest
from unittest.mock import patch

from majeirkn.client import ChatClient
from majeirkn.server import ServerError


class StreamTest(unittest.TestCase):
    delta = b'data: {"choices":[{"delta":{"content":"Oi"}}]}\n'

    def stream(self, data):
        response = io.BytesIO(data)
        self.addCleanup(self.assertTrueClosed, response)
        with patch("urllib.request.urlopen", return_value=response):
            return list(ChatClient("http://localhost").chat_stream([], {}))

    def assertTrueClosed(self, response):
        self.assertTrue(response.closed)

    def test_usage_without_choices(self):
        events = self.stream(self.delta + b'data: {"choices":[],"usage":{"total_tokens":5}}\ndata: [DONE]')
        self.assertEqual(events[0]["text"], "Oi")
        self.assertEqual(events[-1]["usage"]["total_tokens"], 5)

    def test_finish_without_done(self):
        events = self.stream(self.delta + b'data: {"choices":[{"finish_reason":"stop","delta":null}]}')
        self.assertEqual(events[-1]["type"], "done")

    def test_incomplete_or_invalid(self):
        for data in (self.delta, b'data: [DONE]', b'data: {', b'data: {"error":"falha"}'):
            with self.subTest(data=data), self.assertRaises(ServerError):
                self.stream(data)
