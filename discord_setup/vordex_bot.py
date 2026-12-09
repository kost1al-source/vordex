import asyncio
import hashlib
import json
import os
import secrets
import sys
import uuid
from datetime import datetime, timezone
from aiohttp import web
import discord
from discord.ext import commands

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
CONFIG_PATH = os.path.join(BASE_DIR, "bot_config.json")
SUBMISSIONS_PATH = os.path.join(BASE_DIR, "submissions.json")
ACCOUNTS_PATH = os.path.join(BASE_DIR, "accounts.json")
ADMIN_CFG_PATH = os.path.join(BASE_DIR, "admin_config.json")
SESSIONS = {}  # token -> {"role": "admin" | "leader", "username": str}


def load_json(path: str, default):
    if not os.path.exists(path):
        return default
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def save_json(path: str, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)


def hash_password(password: str, salt: str = "") -> str:
    if not salt:
        salt = secrets.token_hex(8)
    digest = hashlib.sha256(f"{salt}:{password}".encode("utf-8")).hexdigest()
    return f"{salt}${digest}"


def verify_password(password: str, stored: str) -> bool:
    if "$" not in stored:
        return password == stored
    salt, _ = stored.split("$", 1)
    return hash_password(password, salt) == stored


def get_admin_credentials():
    env_pass = os.environ.get("ADMIN_PASSWORD", "").strip()
    cfg = load_json(ADMIN_CFG_PATH, {})
    username = os.environ.get("ADMIN_USERNAME", "").strip() or cfg.get("username", "admin")
    if env_pass:
        return username, env_pass, False
    if cfg.get("password_hash"):
        return username, cfg["password_hash"], True
    default_pass = "vordex2026"
    cfg = {"username": username, "password_hash": hash_password(default_pass)}
    save_json(ADMIN_CFG_PATH, cfg)
    print(f"[INFO] Создан админ-логин по умолчанию: {username} / {default_pass} (смени через !vordex_admin_pass)")
    return username, cfg["password_hash"], True


def find_channel(guild: discord.Guild, keyword: str):
    kw = keyword.lower()
    for ch in guild.channels:
        if kw in ch.name.lower():
            return ch
    return None


def find_role(guild: discord.Guild, keyword: str):
    kw = keyword.lower()
    for r in guild.roles:
        if kw in r.name.lower():
            return r
    return None


async def send_log(guild: discord.Guild, text: str):
    ch = find_channel(guild, "логи-сервера")
    if isinstance(ch, discord.TextChannel):
        try:
            await ch.send(text, allowed_mentions=discord.AllowedMentions.none())
        except Exception:
            pass


async def ensure_admin_requests_channel(guild: discord.Guild):
    ch = find_channel(guild, "заявки-с-сайта")
    if ch is not None:
        return ch
    cat_admin = find_channel(guild, "администрация")
    role_admin = find_role(guild, "админ")
    role_owner = find_role(guild, "главнокомандующий")
    role_mod = find_role(guild, "модератор")

    overwrites = {guild.default_role: discord.PermissionOverwrite(view_channel=False)}
    for r in (role_owner, role_admin, role_mod):
        if r is not None:
            overwrites[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True)

    try:
        return await guild.create_text_channel(
            "📥・заявки-с-сайта",
            category=cat_admin if isinstance(cat_admin, discord.CategoryChannel) else None,
            topic="Заявки с сайта (державы, мировая пресса, дипломатия) на одобрение",
            overwrites=overwrites,
            reason="VORDEX auto-setup requests channel"
        )
    except Exception as e:
        print(f"[!] Не удалось создать канал заявок: {e}")
        return None


async def apply_safe_permissions(guild: discord.Guild):
    try:
        base_perms = discord.Permissions(
            view_channel=True, read_message_history=True, send_messages=True,
            send_messages_in_threads=True, create_public_threads=True,
            embed_links=True, attach_files=True, add_reactions=True,
            use_external_emojis=True, connect=True, speak=True, stream=True,
            use_voice_activation=True, change_nickname=True, mention_everyone=False
        )
        await guild.default_role.edit(permissions=base_perms, reason="VORDEX perms sync")
    except Exception as e:
        print(f"  [!] Права @everyone: {e}")

    role_owner = find_role(guild, "главнокомандующий")
    role_admin = find_role(guild, "админ")
    role_mod = find_role(guild, "модератор")
    role_leader = find_role(guild, "лидер державы")

    info_ow = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True, send_messages=False, send_messages_in_threads=False,
            create_public_threads=False, create_private_threads=False,
            add_reactions=True, read_message_history=True
        )
    }
    for r in (role_owner, role_admin):
        if r:
            info_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True)
    if role_mod:
        info_ow[role_mod] = discord.PermissionOverwrite(view_channel=True, manage_messages=True)

    cat_info = find_channel(guild, "информация")
    if isinstance(cat_info, discord.CategoryChannel):
        await cat_info.edit(overwrites=info_ow, reason="VORDEX perms sync")
        for ch in cat_info.channels:
            await ch.edit(overwrites=info_ow, reason="VORDEX perms sync")

    pub_ow = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True, send_messages=False, create_public_threads=False,
            send_messages_in_threads=True, add_reactions=True, read_message_history=True,
            mention_everyone=False
        )
    }
    for r in (role_owner, role_admin):
        if r:
            pub_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True, manage_threads=True)
    if role_mod:
        pub_ow[role_mod] = discord.PermissionOverwrite(view_channel=True, manage_messages=True, manage_threads=True)
    if role_leader:
        pub_ow[role_leader] = discord.PermissionOverwrite(view_channel=True, send_messages_in_threads=True, add_reactions=True)

    for kw in ("реестр-держав", "дипломатия", "мировая-пресса", "голосования"):
        ch = find_channel(guild, kw)
        if ch is not None:
            try:
                await ch.edit(overwrites=pub_ow, reason="VORDEX perms sync")
            except Exception as e:
                print(f"  [!] Права канала {ch.name}: {e}")

    admin_ow = {guild.default_role: discord.PermissionOverwrite(view_channel=False)}
    for r in (role_owner, role_admin, role_mod):
        if r:
            admin_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True)
    cat_admin = find_channel(guild, "администрация")
    if isinstance(cat_admin, discord.CategoryChannel):
        await cat_admin.edit(overwrites=admin_ow, reason="VORDEX perms sync")
        for ch in cat_admin.channels:
            await ch.edit(overwrites=admin_ow, reason="VORDEX perms sync")

    await ensure_admin_requests_channel(guild)


class AcceptRulesView(discord.ui.View):
    def __init__(self):
        super().__init__(timeout=None)

    @discord.ui.button(
        label="✅ Ознакомился с правилами (Получить роль Игрок)",
        style=discord.ButtonStyle.success,
        custom_id="vordex_accept_rules"
    )
    async def accept_rules(self, interaction: discord.Interaction, button: discord.ui.Button):
        guild = interaction.guild
        if guild is None:
            return
        role = find_role(guild, "игрок")
        if role is None:
            await interaction.response.send_message("❌ Роль `🪖 Игрок` не найдена. Обратись к администрации.", ephemeral=True)
            return
        member = interaction.user
        if isinstance(member, discord.Member):
            if role in member.roles:
                await interaction.response.send_message("✅ У тебя уже есть роль **🪖 Игрок**!", ephemeral=True)
                return
            try:
                await member.add_roles(role, reason="Принял правила сервера VORDEX")
                await interaction.response.send_message("🎉 Правила приняты! Выдана роль **🪖 Игрок**.", ephemeral=True)
                await send_log(guild, f"✅ **{member}** (`{member.id}`) принял правила и получил роль {role.name}.")
            except Exception as e:
                await interaction.response.send_message(f"❌ Не удалось выдать роль: {e}", ephemeral=True)


def make_submission_view(sub_id: str, disabled: bool = False) -> discord.ui.View:
    view = discord.ui.View(timeout=None)
    view.add_item(discord.ui.Button(
        label="✅ Одобрить и опубликовать",
        style=discord.ButtonStyle.success,
        custom_id=f"vordex_approve:{sub_id}",
        disabled=disabled
    ))
    view.add_item(discord.ui.Button(
        label="❌ Отклонить",
        style=discord.ButtonStyle.danger,
        custom_id=f"vordex_reject:{sub_id}",
        disabled=disabled
    ))
    return view


def build_public_embed(sub: dict) -> discord.Embed:
    stype = sub.get("type")
    if stype == "nation":
        raw_color = str(sub.get("color", "#E5B84B")).lstrip("#")
        try:
            col = int(raw_color, 16)
        except ValueError:
            col = 0xE5B84B
        tag = sub.get("tag", "").upper()[:6]
        name = sub.get("name", "Безымянная держава")
        emb = discord.Embed(
            title=f"🏛️ [{tag}] {name}" if tag else f"🏛️ {name}",
            description=sub.get("description", ""),
            colour=discord.Colour(col),
            timestamp=datetime.now(timezone.utc)
        )
        emb.add_field(name="👑 Лидер", value=sub.get("leader", "Не указан"), inline=True)
        if sub.get("capital"):
            emb.add_field(name="📍 Столица", value=sub["capital"], inline=True)
        if sub.get("flag_url") and str(sub["flag_url"]).startswith("http"):
            emb.set_thumbnail(url=sub["flag_url"])
        emb.set_footer(text="VORDEX • Официальный реестр держав")
        return emb

    if stype == "press":
        emb = discord.Embed(
            title=f"📰 {sub.get('title', 'Срочный выпуск')}",
            description=sub.get("content", ""),
            colour=discord.Colour(0x3B82F6),
            timestamp=datetime.now(timezone.utc)
        )
        emb.add_field(name="🏛️ Издание / Держава", value=sub.get("nation", "Независимая пресса"), inline=True)
        emb.add_field(name="✍️ Автор", value=sub.get("author", "Корреспондент"), inline=True)
        if sub.get("image_url") and str(sub["image_url"]).startswith("http"):
            emb.set_image(url=sub["image_url"])
        emb.set_footer(text="VORDEX • Мировая Пресса")
        return emb

    note_type = sub.get("note_type", "Заявление")
    color_map = {
        "Союз": 0x22C55E,
        "Торговый пакт": 0xE5B84B,
        "Мирный договор": 0x38BDF8,
        "Ультиматум": 0xF97316,
        "Объявление войны": 0xEF4444,
    }
    col = color_map.get(note_type, 0x94A3B8)
    emb = discord.Embed(
        title=f"🕊️ {note_type}: {sub.get('from_nation', '?')} → {sub.get('to_nation', 'Всем')}",
        description=sub.get("content", ""),
        colour=discord.Colour(col),
        timestamp=datetime.now(timezone.utc)
    )
    emb.add_field(name="✍️ Представитель", value=sub.get("author", "Дипломат"), inline=True)
    emb.set_footer(text="VORDEX • Дипломатический вестник")
    return emb


async def process_submission_decision(guild: discord.Guild, sub_id: str, approve: bool, actor_name: str):
    submissions = load_json(SUBMISSIONS_PATH, {})
    sub = submissions.get(sub_id)
    if not sub:
        return False, "Заявка не найдена"
    if sub.get("status") != "pending":
        return False, f"Уже обработана ({sub.get('status')})"

    if not approve:
        sub["status"] = f"rejected by {actor_name}"
        save_json(SUBMISSIONS_PATH, submissions)
        await update_discord_request_message(guild, sub, f"❌ Отклонено: {actor_name}", 0xEF4444)
        return True, "Отклонено"

    stype = sub.get("type")
    target_kw = {"nation": "реестр-держав", "press": "мировая-пресса", "diplomacy": "дипломатия"}[stype]
    target_ch = find_channel(guild, target_kw)
    if target_ch is None:
        return False, f"Канал {target_kw} не найден"

    pub_embed = build_public_embed(sub)
    no_ping = discord.AllowedMentions.none()
    if isinstance(target_ch, discord.ForumChannel):
        await target_ch.create_thread(name=pub_embed.title[:95], embed=pub_embed, allowed_mentions=no_ping)
    elif isinstance(target_ch, discord.TextChannel):
        await target_ch.send(embed=pub_embed, allowed_mentions=no_ping)

    if stype == "nation":
        leader_name = str(sub.get("leader", "")).strip().lstrip("@").lower()
        role_leader = find_role(guild, "лидер державы")
        if leader_name and role_leader is not None:
            for m in guild.members:
                if m.name.lower() == leader_name or m.display_name.lower() == leader_name:
                    try:
                        await m.add_roles(role_leader, reason="Одобрена регистрация державы")
                    except Exception:
                        pass
                    break

    sub["status"] = f"approved by {actor_name}"
    save_json(SUBMISSIONS_PATH, submissions)
    await update_discord_request_message(guild, sub, f"✅ Одобрено и опубликовано: {actor_name}", 0x22C55E)
    await send_log(guild, f"📢 **{actor_name}** одобрил заявку ({stype}) в {target_ch.mention}.")
    return True, "Одобрено и опубликовано"


async def update_discord_request_message(guild: discord.Guild, sub: dict, footer_text: str, color_hex: int):
    msg_id = sub.get("discord_message_id")
    ch_id = sub.get("discord_channel_id")
    if not msg_id or not ch_id:
        return
    ch = guild.get_channel(ch_id)
    if not isinstance(ch, discord.TextChannel):
        return
    try:
        msg = await ch.fetch_message(msg_id)
        emb = msg.embeds[0] if msg.embeds else discord.Embed(title="Заявка")
        emb.colour = discord.Colour(color_hex)
        emb.set_footer(text=footer_text)
        await msg.edit(embed=emb, view=make_submission_view(sub.get("id", ""), disabled=True))
    except Exception:
        pass


def create_bot(enable_members: bool) -> commands.Bot:
    intents = discord.Intents.default()
    intents.guilds = True
    intents.members = enable_members

    bot = commands.Bot(command_prefix="!", intents=intents)

    def get_session(request):
        auth = request.headers.get("Authorization", "")
        if auth.startswith("Bearer "):
            tok = auth[7:].strip()
            return SESSIONS.get(tok)
        return None

    async def start_http_api():
        app = web.Application()
        cors = {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
            "Access-Control-Allow-Headers": "Content-Type, Authorization",
        }

        async def handle_options(request):
            return web.Response(status=204, headers=cors)

        async def handle_health(request):
            return web.json_response({"ok": True, "bot": str(bot.user)}, headers=cors)

        async def handle_login(request):
            try:
                body = await request.json()
            except Exception:
                return web.json_response({"ok": False, "error": "Invalid JSON"}, status=400, headers=cors)

            username = str(body.get("username", "")).strip()
            password = str(body.get("password", ""))
            if not username or not password:
                return web.json_response({"ok": False, "error": "Введите логин и пароль"}, status=400, headers=cors)

            admin_user, admin_secret, is_hashed = get_admin_credentials()
            if username == admin_user:
                ok = verify_password(password, admin_secret) if is_hashed else (password == admin_secret)
                if ok:
                    tok = secrets.token_urlsafe(24)
                    SESSIONS[tok] = {"role": "admin", "username": admin_user}
                    return web.json_response({"ok": True, "role": "admin", "token": tok, "username": admin_user}, headers=cors)

            accounts = load_json(ACCOUNTS_PATH, {})
            acc = accounts.get(username)
            if acc and verify_password(password, acc.get("password_hash", "")):
                tok = secrets.token_urlsafe(24)
                SESSIONS[tok] = {"role": "leader", "username": username}
                safe_acc = {
                    "username": username,
                    "nation_name": acc.get("nation_name", ""),
                    "nation_tag": acc.get("nation_tag", ""),
                    "discord_name": acc.get("discord_name", ""),
                }
                return web.json_response({"ok": True, "role": "leader", "token": tok, "account": safe_acc}, headers=cors)

            return web.json_response({"ok": False, "error": "Неверный логин или пароль"}, status=401, headers=cors)

        async def handle_me(request):
            sess = get_session(request)
            if not sess:
                return web.json_response({"ok": False}, status=401, headers=cors)
            if sess["role"] == "admin":
                return web.json_response({"ok": True, "role": "admin", "username": sess["username"]}, headers=cors)
            acc = load_json(ACCOUNTS_PATH, {}).get(sess["username"], {})
            return web.json_response({
                "ok": True,
                "role": "leader",
                "account": {
                    "username": sess["username"],
                    "nation_name": acc.get("nation_name", ""),
                    "nation_tag": acc.get("nation_tag", ""),
                    "discord_name": acc.get("discord_name", ""),
                }
            }, headers=cors)

        async def handle_admin_accounts_get(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            accounts = load_json(ACCOUNTS_PATH, {})
            items = [
                {
                    "username": uname,
                    "nation_name": v.get("nation_name", ""),
                    "nation_tag": v.get("nation_tag", ""),
                    "discord_name": v.get("discord_name", ""),
                    "created_at": v.get("created_at", ""),
                }
                for uname, v in accounts.items()
            ]
            return web.json_response({"ok": True, "accounts": items}, headers=cors)

        async def handle_admin_accounts_post(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            try:
                body = await request.json()
            except Exception:
                return web.json_response({"ok": False, "error": "Invalid JSON"}, status=400, headers=cors)

            action = body.get("action", "create")
            username = str(body.get("username", "")).strip()
            accounts = load_json(ACCOUNTS_PATH, {})

            if action == "delete":
                if username in accounts:
                    del accounts[username]
                    save_json(ACCOUNTS_PATH, accounts)
                return web.json_response({"ok": True}, headers=cors)

            password = str(body.get("password", "")).strip()
            nation_name = str(body.get("nation_name", "")).strip()
            nation_tag = str(body.get("nation_tag", "")).strip().upper()[:5]
            discord_name = str(body.get("discord_name", "")).strip()

            if not username or not password or not nation_name:
                return web.json_response({"ok": False, "error": "Заполни логин, пароль и название державы"}, status=400, headers=cors)

            accounts[username] = {
                "password_hash": hash_password(password),
                "nation_name": nation_name,
                "nation_tag": nation_tag,
                "discord_name": discord_name,
                "created_at": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M"),
            }
            save_json(ACCOUNTS_PATH, accounts)
            return web.json_response({"ok": True}, headers=cors)

        async def handle_admin_submissions_get(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            submissions = load_json(SUBMISSIONS_PATH, {})
            pending = [v for v in submissions.values() if v.get("status") == "pending"]
            pending.reverse()
            return web.json_response({"ok": True, "submissions": pending}, headers=cors)

        async def handle_admin_moderate(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            if not bot.guilds:
                return web.json_response({"ok": False, "error": "Бот не подключён к серверу"}, status=503, headers=cors)
            try:
                body = await request.json()
            except Exception:
                return web.json_response({"ok": False, "error": "Invalid JSON"}, status=400, headers=cors)

            sub_id = str(body.get("id", ""))
            approve = bool(body.get("approve", False))
            ok, msg = await process_submission_decision(bot.guilds[0], sub_id, approve, f"Admin ({sess['username']})")
            return web.json_response({"ok": ok, "message": msg}, status=200 if ok else 400, headers=cors)

        async def handle_submit(request):
            try:
                payload = await request.json()
            except Exception:
                return web.json_response({"ok": False, "error": "Invalid JSON"}, status=400, headers=cors)

            stype = payload.get("type")
            if stype not in ("nation", "press", "diplomacy"):
                return web.json_response({"ok": False, "error": "Неизвестный тип заявки"}, status=400, headers=cors)

            # Для объявлений в прессу и дипломатию требуется вход по учётке лидера (или админа)
            sess = get_session(request)
            if stype in ("press", "diplomacy"):
                if not sess:
                    return web.json_response({"ok": False, "error": "Сначала войди под учёткой лидера страны!"}, status=401, headers=cors)
                if sess["role"] == "leader":
                    acc = load_json(ACCOUNTS_PATH, {}).get(sess["username"], {})
                    tag = acc.get("nation_tag", "")
                    nname = acc.get("nation_name", "")
                    full_nation = f"[{tag}] {nname}" if tag else nname
                    if stype == "press":
                        payload["nation"] = full_nation or payload.get("nation", "")
                        payload["author"] = acc.get("discord_name") or sess["username"]
                    else:
                        payload["from_nation"] = full_nation or payload.get("from_nation", "")
                        payload["author"] = acc.get("discord_name") or sess["username"]

            if not bot.guilds:
                return web.json_response({"ok": False, "error": "Бот не подключён к серверу"}, status=503, headers=cors)

            guild = bot.guilds[0]
            req_ch = await ensure_admin_requests_channel(guild)
            if req_ch is None:
                return web.json_response({"ok": False, "error": "Канал заявок не найден"}, status=500, headers=cors)

            sub_id = uuid.uuid4().hex[:10]
            payload["id"] = sub_id
            payload["status"] = "pending"
            payload["created_at"] = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M")

            type_labels = {"nation": "🏛️ Новая держава", "press": "📰 Мировая пресса", "diplomacy": "🕊️ Дипломатия"}
            preview_embed = build_public_embed(payload)
            preview_embed.title = f"[ЗАЯВКА: {type_labels[stype]}] {preview_embed.title}"

            sent_msg = await req_ch.send(
                embed=preview_embed,
                view=make_submission_view(sub_id),
                allowed_mentions=discord.AllowedMentions.none()
            )
            payload["discord_message_id"] = sent_msg.id
            payload["discord_channel_id"] = req_ch.id

            submissions = load_json(SUBMISSIONS_PATH, {})
            submissions[sub_id] = payload
            save_json(SUBMISSIONS_PATH, submissions)

            return web.json_response({"ok": True, "id": sub_id}, headers=cors)

        for path in ("/api/submit", "/api/login", "/api/me", "/api/admin/accounts", "/api/admin/submissions", "/api/admin/moderate"):
            app.router.add_route("OPTIONS", path, handle_options)

        app.router.add_get("/health", handle_health)
        app.router.add_post("/api/login", handle_login)
        app.router.add_get("/api/me", handle_me)
        app.router.add_get("/api/admin/accounts", handle_admin_accounts_get)
        app.router.add_post("/api/admin/accounts", handle_admin_accounts_post)
        app.router.add_get("/api/admin/submissions", handle_admin_submissions_get)
        app.router.add_post("/api/admin/moderate", handle_admin_moderate)
        app.router.add_post("/api/submit", handle_submit)

        runner = web.AppRunner(app)
        await runner.setup()
        port = int(os.environ.get("PORT", "8080"))
        site = web.TCPSite(runner, "0.0.0.0", port)
        await site.start()
        print(f"HTTP API запущен на порту {port}")

    @bot.event
    async def on_ready():
        bot.add_view(AcceptRulesView())
        get_admin_credentials()
        if not getattr(bot, "_http_started", False):
            bot._http_started = True
            bot.loop.create_task(start_http_api())
        for g in bot.guilds:
            await ensure_admin_requests_channel(g)
        print("==========================================")
        print(f"VORDEX Бот запущен: {bot.user}")
        print(f"Серверов: {len(bot.guilds)} | Members Intent: {'ВКЛ' if enable_members else 'ВЫКЛ'}")
        print("==========================================")

    @bot.event
    async def on_interaction(interaction: discord.Interaction):
        if interaction.type != discord.InteractionType.component or not interaction.data:
            return
        cid = interaction.data.get("custom_id", "")
        if not (cid.startswith("vordex_approve:") or cid.startswith("vordex_reject:")):
            return

        action, sub_id = cid.split(":", 1)
        guild = interaction.guild
        if guild is None:
            return
        member = interaction.user
        if isinstance(member, discord.Member) and not (member.guild_permissions.administrator or member.guild_permissions.manage_messages):
            await interaction.response.send_message("❌ Одобрять заявки могут только администраторы и модераторы.", ephemeral=True)
            return

        await interaction.response.defer(ephemeral=True)
        ok, msg = await process_submission_decision(guild, sub_id, action == "vordex_approve", member.display_name)
        await interaction.followup.send(("✅ " if ok else "❌ ") + msg, ephemeral=True)

    @bot.command(name="vordex_fix_perms")
    @commands.has_permissions(administrator=True)
    async def fix_perms_cmd(ctx: commands.Context):
        await ctx.send("⏳ Обновляю права ролей и каналов...", allowed_mentions=discord.AllowedMentions.none())
        await apply_safe_permissions(ctx.guild)
        await ctx.send("✅ Права ролей и каналов обновлены!", allowed_mentions=discord.AllowedMentions.none())

    @bot.command(name="vordex_admin_pass")
    @commands.has_permissions(administrator=True)
    async def set_admin_pass_cmd(ctx: commands.Context, new_password: str = ""):
        if len(new_password.strip()) < 4:
            await ctx.send("❌ Пароль должен быть минимум 4 символа.", allowed_mentions=discord.AllowedMentions.none())
            return
        cfg = load_json(ADMIN_CFG_PATH, {"username": "admin"})
        cfg["password_hash"] = hash_password(new_password.strip())
        save_json(ADMIN_CFG_PATH, cfg)
        try:
            await ctx.message.delete()
        except Exception:
            pass
        await ctx.send("✅ Админ-пароль для веб-панели обновлён!", allowed_mentions=discord.AllowedMentions.none())

    @bot.event
    async def on_member_join(member: discord.Member):
        guild = member.guild
        role = find_role(guild, "игрок")
        if role is not None:
            try:
                await member.add_roles(role, reason="Автовыдача роли новому игроку VORDEX")
            except Exception as e:
                await send_log(guild, f"⚠️ Не удалось выдать роль новичку `{member}`: {e}")

        ch_welcome = find_channel(guild, "общалка")
        if isinstance(ch_welcome, discord.TextChannel):
            embed = discord.Embed(
                title="🪖 Новый участник на сервере VORDEX!",
                description=(
                    f"Добро пожаловать, **{member.display_name}**!\n"
                    "Ознакомься с правилами, инструкцией по входу и гайдом по **PolitMod** в разделе **ИНФОРМАЦИЯ**."
                ),
                colour=discord.Colour(0xE5B84B)
            )
            embed.set_thumbnail(url=member.display_avatar.url)
            try:
                await ch_welcome.send(embed=embed, allowed_mentions=discord.AllowedMentions.none())
            except Exception:
                pass

        await send_log(guild, f"➕ Зашёл новый участник: **{member}** (`{member.id}`). Выдана роль Игрок.")

    @bot.event
    async def on_member_remove(member: discord.Member):
        await send_log(member.guild, f"➖ Покинул сервер: **{member}** (`{member.id}`).")

    @bot.event
    async def on_message_delete(message: discord.Message):
        if message.guild is None or message.author.bot:
            return
        content = message.content[:500] if message.content else "[вложение/embed]"
        await send_log(
            message.guild,
            f"🗑️ Удалено сообщение от **{message.author}** в {message.channel.mention}:\n> {content}"
        )

    return bot


if __name__ == "__main__":
    token = os.environ.get("DISCORD_TOKEN", "").strip()
    if not token:
        print("=== VORDEX Бот (24/7 + Учётки + Заявки с сайта) ===")
        token = input("Вставь токен Discord-бота и нажми Enter: ").strip()
    if not token:
        print("Токен не введён. Выход.")
        sys.exit(1)

    try:
        bot = create_bot(enable_members=True)
        bot.run(token)
    except discord.errors.PrivilegedIntentsRequired:
        print("\n[!] Server Members Intent не включён на сайте Discord.")
        print("[!] Запускаю бота в режиме без Members Intent (API + учётки + кнопки работают)...\n")
        bot = create_bot(enable_members=False)
        bot.run(token)
