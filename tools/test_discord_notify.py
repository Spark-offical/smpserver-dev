"""Offline tests. No Discord credentials or network access required."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import discord_notify as notify


PREFIX = "[12:34:56] [Server thread/INFO]: "
START = PREFIX+'Done (46.284s)! For help, type "help"\n'
JOIN = PREFIX+"Test_01 joined the game\n"
LEAVE = PREFIX+"Test_01 left the game\n"


class NotificationTest(unittest.TestCase):
    def test_filter(self):
        for text in ("<Test_01> Someone joined the game", "Test_01 issued server command: /guns",
                     "Test_01[/127.0.0.1:55555] logged in", "[Kestrel] Range pack / Test_01 / ACCEPTED",
                     "Stopping server", "Test_01 left the game because ...", "@everyone joined the game"):
            self.assertIsNone(notify.event(PREFIX+text))
        self.assertIsNone(notify.event(JOIN.strip().replace("Server thread","Async Chat Thread")))

    @patch.object(notify,"get_hook",return_value="local")
    @patch.object(notify,"post",return_value=True)
    def test_lifecycle(self,post,hook):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory)/"latest.log"
            log.write_text(START+JOIN)
            status = notify.Status(log)
            self.assertEqual(list(status.lines()),[])
            log.rename(log.with_suffix(".old"))
            log.write_text(START+START+JOIN+PREFIX+"<Test_01> private\n"+LEAVE)
            status.done.set()
            status.run()
            self.assertEqual([call.args[1] for call in post.call_args_list],[
                "サーバーが起動しました", "`Test_01` が参加しました",
                "`Test_01` が退出しました", "サーバーが終了しました"])
            hook.assert_called_once_with("status")

    def test_partial_lines(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory)/"latest.log"
            status = notify.Status(log)
            log.write_bytes(JOIN[:-1].encode())
            self.assertEqual(list(status.lines()),[])
            with log.open("ab") as stream:
                stream.write(b"\n")
            self.assertEqual(list(status.lines()),[JOIN.strip()])
            self.assertEqual(list(status.lines()),[])

    @patch.object(notify,"urlopen")
    @patch.object(notify,"get_hook",return_value="https://example.invalid/webhook")
    @patch("builtins.print")
    def test_announcement(self,output,hook,request):
        request.return_value.__enter__.return_value.status=200
        with patch("builtins.input",side_effect=["Update","@everyone","","cancel"]):
            notify.announce()
        request.assert_not_called()
        with patch("builtins.input",side_effect=["Update","Line 1","Line 2","","SEND"]):
            notify.announce()
        hook.assert_called_with("updates")
        request.assert_called_once()
        body=json.loads(request.call_args.args[0].data)
        self.assertEqual(body["allowed_mentions"]["parse"],[])
        self.assertEqual(body["embeds"][0]["description"],"Line 1\nLine 2")


if __name__=="__main__":
    unittest.main()
