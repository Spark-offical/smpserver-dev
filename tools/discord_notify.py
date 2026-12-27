"""Local announcements and a strict allow-list for Paper lifecycle notices."""
from datetime import datetime, timezone
from getpass import getpass
from pathlib import Path
from threading import Event, Thread
from urllib.error import HTTPError
from urllib.request import Request, urlopen
import json, os, re, subprocess, sys, time

ROOT = Path(__file__).resolve().parents[1]
SETTINGS = ROOT / ".work/discord"
LOG = ROOT / "server/logs/latest.log"
HOOK = re.compile(r"https://discord\.com/api/webhooks/\d+/[A-Za-z0-9_-]{50,}")
LINE = re.compile(r"\[\d\d:\d\d:\d\d\] \[Server thread/INFO\]: (.*)")
PLAYER = re.compile(r"([a-zA-Z0-9_]{1,16}) (joined|left) the game")


def protect(value, *, encrypt):
    # Windows DPAPI, bound to the launcher's user. Neither URL nor cleartext
    # credentials are passed as command-line arguments or written to logs.
    command = ("ConvertTo-SecureString -AsPlainText -Force -String ([Console]::ReadLine()) | ConvertFrom-SecureString"
               if encrypt else
               "$s=ConvertTo-SecureString -String ([Console]::ReadLine()); [Net.NetworkCredential]::new('', $s).Password")
    powershell = Path(os.environ["SystemRoot"]) / "System32/WindowsPowerShell/v1.0/powershell.exe"
    result = subprocess.run([str(powershell), "-NoProfile", "-NonInteractive", "-Command",
                             "$ErrorActionPreference='Stop'; "+command],
                            input=value+"\n", text=True, capture_output=True, timeout=10,
                            env={k:v for k,v in os.environ.items() if k.upper()!="PSMODULEPATH"},
                            creationflags=subprocess.CREATE_NO_WINDOW)
    output = result.stdout.strip()
    if result.returncode or not (re.fullmatch("[A-Fa-f0-9]{100,}",output) if encrypt else HOOK.fullmatch(output)):
        raise ValueError("Discord settings unavailable")
    return output


def get_hook(channel):
    path = SETTINGS / (channel+".dpapi")
    return protect(path.read_text(encoding="ascii").strip(), encrypt=False)


def post(url, title, description, color):
    embed = {"title":title, "color":color, "timestamp":datetime.now(timezone.utc).isoformat()}
    if description:
        embed["description"] = description
    body = json.dumps({"embeds":[embed], "allowed_mentions":{"parse":[]}}).encode()
    request = Request(url+"?wait=true", data=body,
                      headers={"Content-Type":"application/json", "User-Agent":"Kestrel/1.0"})
    for attempt in range(3):
        try:
            with urlopen(request,timeout=5) as response:
                return response.status in (200,204)
        except HTTPError as error:
            if error.code!=429 or attempt==2:
                return False
            try:
                delay = float(json.load(error)["retry_after"])
            except (ValueError, KeyError, TypeError, OSError):
                return False
            if not 0 <= delay <= 8:
                return False
            time.sleep(delay+.1)
        except OSError:
            return False


def event(line):
    match = LINE.fullmatch(line)
    if not match:
        return None
    message = match.group(1)
    if re.fullmatch(r'Done \([0-9.]+s\)! For help, type "help"',message):
        return "start", "サーバーが起動しました", 0x47DFAD
    player = PLAYER.fullmatch(message)
    if player:
        name, action = player.groups()
        if action=="joined":
            return "join", f"`{name}` が参加しました", 0x60C8F2
        return "leave", f"`{name}` が退出しました", 0xF6BF62
    return None


class Status:
    """Follow only new complete lines. HTTP runs outside the server control loop."""
    def __init__(self, log=LOG, running=False):
        self.log, self.running = log, running
        self.done = Event()
        self.identity, self.offset = None, 0
        try:
            info = log.stat()
            self.identity, self.offset = info.st_ino, info.st_size
        except OSError:
            pass

    def lines(self):
        # Reopen on every poll so Paper can rotate latest.log on Windows.
        try:
            with self.log.open("rb") as stream:
                info = os.fstat(stream.fileno())
                if info.st_ino!=self.identity or info.st_size<self.offset:
                    self.identity, self.offset = info.st_ino, 0
                stream.seek(self.offset)
                while raw := stream.readline():
                    if not raw.endswith(b"\n"):
                        break
                    self.offset += len(raw)
                    yield raw.decode("utf-8","replace").rstrip("\r\n")
        except OSError:
            return

    def run(self):
        try:
            url = get_hook("status")
        except (ValueError,OSError,subprocess.SubprocessError):
            print("Discord status disabled. Check local settings.",flush=True)
            return
        def send(title,color):
            if not post(url,title,"",color):
                print("Discord status delivery failed.",flush=True)
        print("Discord status active.",flush=True)
        while True:
            finishing = self.done.wait(.4)
            events = [notice for line in self.lines() if (notice := event(line))]
            for kind,title,color in events:
                if kind=="start":
                    if self.running:
                        continue
                    self.running = True
                if self.running:
                    send(title,color)
            if finishing:
                if self.running:
                    send("サーバーが終了しました",0xED777C)
                return

    def start(self):
        self.thread = Thread(target=self.run, name="discord-status", daemon=True)
        self.thread.start()

    def finish(self):
        self.done.set()
        self.thread.join(timeout=15)


def announce():
    url = get_hook("updates")
    title = input("アップデートのタイトル > ").strip()
    print("本文を入力してください。空行で入力終了します。")
    lines = []
    while line := input():
        lines.append(line)
    body = "\n".join(lines).strip()
    if not (0<len(title)<=128 and 0<len(body)<=2000):
        sys.exit("タイトルは1〜128文字、本文は1〜2000文字で入力してください。")
    print("\n--- Discord アップデート情報 ---",title,body,sep="\n")
    if input("\n送信するには SEND と入力 > ").strip()!="SEND":
        print("送信をキャンセルしました。")
        return
    if not post(url,title,body,0x55F6CF):
        sys.exit("Discordへの送信を確認できませんでした。")
    print("投稿しました。")


if __name__=="__main__":
    args = sys.argv[1:]
    if args in (["set","updates"],["set","status"]):
        url = getpass("Discord Webhook URL > ").strip()
        if not HOOK.fullmatch(url):
            sys.exit("Invalid webhook URL.")
        SETTINGS.mkdir(parents=True,exist_ok=True)
        (SETTINGS/(args[1]+".dpapi")).write_text(protect(url,encrypt=True),encoding="ascii")
    elif args==["announce"]:
        announce()
    else:
        sys.exit("Use announce or set {updates|status}.")
