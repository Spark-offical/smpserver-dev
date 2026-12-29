"""Windows launcher for the local Kestrel range. Python 3.11+, Java 21."""
from pathlib import Path
from contextlib import closing
import hashlib, shutil, socket, subprocess, sys, time
from discord_notify import Status

ROOT = Path(__file__).resolve().parents[1]
SERVER = ROOT / "server"
STOP = SERVER / "stop.request"
PID = SERVER / "range.pid"
PAPER_SHA = "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1"

def stop():
    if PID.exists():
        STOP.write_text("stop")
        for _ in range(150):
            if not PID.exists():
                break
            time.sleep(0.4)
        else:
            sys.exit("Check server/logs/latest.log for shutdown progress.")
    print("REDLINE RUN stopped.")

def start():
    for port in (25565,):
        with closing(socket.socket()) as check:
            if check.connect_ex(("127.0.0.1",port)) == 0:
                sys.exit(f"Local port {port} is busy. If REDLINE RUN is already running, join 127.0.0.1.")
    config=(SERVER / "server.properties").read_text(encoding="latin-1").splitlines()
    props=dict(x.split("=",1) for x in config if "=" in x and not x.startswith("#"))
    for name,value in (("online-mode","true"),("server-ip","127.0.0.1"),("server-port","25565"),
                       ("enable-rcon","false"),("level-name","world")):
        if props.get(name)!=value:
            sys.exit(f"Expected dedicated range setting {name}={value}")
    if "eula=true" not in (SERVER/"eula.txt").read_text().splitlines():
        sys.exit("Minecraft EULA acceptance required. https://www.minecraft.net/ja-jp/eula")
    paper=SERVER/"paper.jar"
    if hashlib.sha256(paper.read_bytes()).hexdigest()!=PAPER_SHA:
        sys.exit("Unexpected Paper binary. Expected 1.21.11 build 133.")
    jar=ROOT/"build/libs/Kestrel.jar"
    if jar.is_file():
        shutil.copyfile(jar,SERVER/"plugins/Kestrel.jar")
    if not (SERVER/"plugins/Kestrel.jar").is_file():
        sys.exit("Build the plugin with gradlew.bat build first.")
    STOP.unlink(missing_ok=True)
    status=Status()
    print("REDLINE RUN / CENTRAL   |   Java 1.21.11   |   127.0.0.1   |   Use Stop.cmd to save and exit.",flush=True)
    proc=subprocess.Popen(["java","-Xms512M","-Xmx2G","-Dkestrel.range=true","-Dfile.encoding=UTF-8",
                           "-Dterminal.jline=false","-jar","paper.jar","--nogui"],cwd=SERVER,
                          stdin=subprocess.PIPE, creationflags=getattr(subprocess,"CREATE_NEW_PROCESS_GROUP",0))
    PID.write_text(str(proc.pid))
    status.start()
    try:
        while proc.poll() is None and not STOP.exists():
            time.sleep(.4)
    except KeyboardInterrupt:
        pass
    finally:
        if proc.poll() is None:
            proc.stdin.write(b"stop\n")
            proc.stdin.flush()
            proc.wait()
        STOP.unlink(missing_ok=True)
        PID.unlink(missing_ok=True)
        status.finish()
    sys.exit(proc.returncode)

if __name__=="__main__":
    stop() if sys.argv[1:]==["stop"] else start()
