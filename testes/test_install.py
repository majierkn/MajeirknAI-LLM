"""Simula pkg, curl e o arquivo de release em diretório temporário."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest
import hashlib
import tarfile

ROOT = Path(__file__).resolve().parents[1]


class Install(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.build = self.root/'install'
        self.env = dict(os.environ, PATH=str(self.root)+':'+os.environ['PATH'],
                        LLAMA_BUILD_DIR=str(self.build), HOME=str(self.root),
                        MAJEIRKN_RUNTIME_URL='https://github.com/majierkn/MajeirknAI-LLM/releases/download/test/archive')
        for name,body in [('pkg','exit 0'),('curl','cp "$HOME/archive" "${!#}"'),
                          ('llama-server','echo --model ok')]:
            path = self.root/name
            path.write_text('#!/bin/bash\n'+body+'\n')
            path.chmod(0o700)
        archive=self.root/'archive'
        with tarfile.open(archive,'w:gz') as tar:
            tar.add(self.root/'llama-server',arcname='runtime/bin/llama-server')
        self.env['MAJEIRKN_RUNTIME_SHA256']=hashlib.sha256(archive.read_bytes()).hexdigest()

    def invoke(self,name="install"):
        return subprocess.run(['bash', ROOT/'scripts'/f'{name}.sh'],env=self.env,capture_output=True)

    def test_fresh_repeat_invalid_and_interrupted(self):
        for _ in range(2):
            r=self.invoke()
            self.assertEqual(r.returncode,0,r.stderr)
        previous=(self.build/'current').resolve()
        self.env['MAJEIRKN_RUNTIME_SHA256']='0'*64
        self.assertNotEqual(self.invoke().returncode,0)
        (self.root/'curl').write_text('#!/bin/bash\nexit 18\n')
        self.assertNotEqual(self.invoke().returncode,0)
        self.assertEqual((self.build/'current').resolve(),previous)

    def test_bootstrap_preserves(self):
        self.env['MAJEIRKN_DIR']=str(self.root)
        self.assertNotEqual(self.invoke('bootstrap').returncode,0)
        self.assertTrue((self.root/'archive').is_file())
