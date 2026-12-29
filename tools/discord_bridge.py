"""Discord channel -> Minecraft chat bridge for the local range server.

Discord -> game: this bot forwards messages from the configured channel to the
plugin's localhost endpoint. Game -> Discord is handled inside the plugin with
the same bot token (see discord-bot-token in plugins/Kestrel/config.yml).

Setup:  python tools/discord_bridge.py set      # store the bot token once
Run:    python tools/discord_bridge.py          # keep running beside Start.cmd
"""
from getpass import getpass
import asyncio, json, re, sys, urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from discord_notify import protect

ROOT = Path(__file__).resolve().parents[1]
TOKEN_FILE = ROOT / ".work" / "discord" / "bot.dpapi"
CONFIG = ROOT / "server" / "plugins" / "Kestrel" / "config.yml"
API = "https://discord.com/api/v10"


def setting(name):
    match = re.search(r"(?m)^" + re.escape(name) + r":\s*(\S+)\s*$",
                      CONFIG.read_text(encoding="utf-8"))
    return match.group(1).strip("\"'") if match else ""


def token():
    return protect(TOKEN_FILE.read_text(encoding="ascii").strip(), encrypt=False) \
        if TOKEN_FILE.exists() else ""


def configure():
    value = getpass("Discord Bot Token > ").strip()
    # Bot tokens are three base64url segments. Anything else is a paste mistake.
    if len(value.split(".")) != 3:
        sys.exit("Bot token の形式が違います。Developer Portal の Bot ページからコピーしてください。")
    TOKEN_FILE.parent.mkdir(parents=True, exist_ok=True)
    TOKEN_FILE.write_text(protect(value, encrypt=True), encoding="ascii")
    # The plugin posts Minecraft chat with the same token.
    config = CONFIG.read_text(encoding="utf-8")
    config = re.sub(r'(?m)^discord-bot-token:.*$',
                    'discord-bot-token: "' + value + '"', config)
    CONFIG.write_text(config, encoding="utf-8")
    print("Bot token を保存しました（bridge 用と plugins/Kestrel/config.yml の両方）。")


async def run():
    try:
        import discord
    except ImportError:
        sys.exit("discord.py がありません。pip install discord.py を実行してください。")
    channel_id = int(setting("discord-channel-id") or 0)
    port = int(setting("discord-bridge-port") or 25620)
    if not channel_id:
        sys.exit("server/plugins/Kestrel/config.yml に discord-channel-id を設定してください。")
    intents = discord.Intents.default()
    intents.message_content = True  # Developer Portal で Message Content Intent の有効化が必要
    client = discord.Client(intents=intents)

    @client.event
    async def on_ready():
        print(f"Discord bridge ready. channel={channel_id} -> 127.0.0.1:{port}/chat", flush=True)

    @client.event
    async def on_message(message):
        if message.author.bot or message.channel.id != channel_id:
            return
        text = message.content.strip()
        if not text:
            text = "[添付ファイル]" if message.attachments else "[スタンプ/リアクション]"
        body = json.dumps({"name": message.author.display_name, "text": text},
                          ensure_ascii=False).encode("utf-8")
        request = urllib.request.Request(
            f"http://127.0.0.1:{port}/chat", data=body,
            headers={"Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=5) as response:
                response.read()
        except OSError as error:
            print("ゲームへの転送に失敗しました（サーバー起動中ですか）:", error, flush=True)

    await client.start(token())


if __name__ == "__main__":
    if sys.argv[1:] == ["set"]:
        configure()
    else:
        secret = token()
        if not secret:
            sys.exit("Bot token 未設定です。python tools/discord_bridge.py set を先に実行してください。")
        try:
            asyncio.run(run())
        except KeyboardInterrupt:
            pass
