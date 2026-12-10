import asyncio
import hashlib
import io
import json
import os
import secrets
import sys
import uuid
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo
from aiohttp import web
import discord
from discord.ext import commands

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
CONFIG_PATH = os.path.join(BASE_DIR, "bot_config.json")
SUBMISSIONS_PATH = os.path.join(BASE_DIR, "submissions.json")
ACCOUNTS_PATH = os.path.join(BASE_DIR, "accounts.json")
ADMIN_CFG_PATH = os.path.join(BASE_DIR, "admin_config.json")
WARS_PATH = os.path.join(BASE_DIR, "wars.json")
MC_NATIONS_PATH = os.path.join(BASE_DIR, "mc_nations.json")
SESSIONS = {}  # token -> {"role": "admin" | "leader", "username": str}

try:
    PRAGUE_TZ = ZoneInfo("Europe/Prague")
except Exception:
    PRAGUE_TZ = timezone(timedelta(hours=1))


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
    print(f"[INFO] Создан админ-логин по умолчанию: {username} / {default_pass}")
    return username, cfg["password_hash"], True


def next_day_18_prague_ts() -> int:
    now_prague = datetime.now(PRAGUE_TZ)
    tomorrow = (now_prague + timedelta(days=1)).date()
    dt = datetime(tomorrow.year, tomorrow.month, tomorrow.day, 18, 0, 0, tzinfo=PRAGUE_TZ)
    return int(dt.timestamp())


def format_prague(ts: int) -> str:
    dt = datetime.fromtimestamp(ts, tz=PRAGUE_TZ)
    return dt.strftime("%d.%m.%Y %H:%M (Прага)")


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


def find_defender_mention(guild: discord.Guild, to_nation: str) -> str:
    target = to_nation.strip().lower()
    accounts = load_json(ACCOUNTS_PATH, {})
    discord_nick = ""
    for _, acc in accounts.items():
        nname = str(acc.get("nation_name", "")).strip().lower()
        ntag = str(acc.get("nation_tag", "")).strip().lower()
        full = f"[{ntag}] {nname}" if ntag else nname
        if target in (nname, ntag, full) or (ntag and f"[{ntag}]" in target) or (nname and nname in target):
            discord_nick = str(acc.get("discord_name", "")).strip()
            break

    if not discord_nick:
        return f"**{to_nation}**"

    clean = discord_nick.lstrip("@").lower()
    for m in guild.members:
        if m.name.lower() == clean or m.display_name.lower() == clean or str(m.id) == clean:
            return m.mention
    return f"**@{clean}**"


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
            topic="Заявки с сайта (мировая пресса, дипломатия и войны) на одобрение",
            overwrites=overwrites,
            reason="VORDEX auto-setup requests channel"
        )
    except Exception as e:
        print(f"[!] Не удалось создать канал заявок: {e}")
        return None


async def ensure_db_channel(guild: discord.Guild):
    ch = find_channel(guild, "база-данных")
    if ch is not None:
        return ch
    cat_admin = find_channel(guild, "администрация")
    role_admin = find_role(guild, "админ")
    role_owner = find_role(guild, "главнокомандующий")
    overwrites = {guild.default_role: discord.PermissionOverwrite(view_channel=False)}
    for r in (role_owner, role_admin):
        if r is not None:
            overwrites[r] = discord.PermissionOverwrite(view_channel=True, send_messages=False, read_message_history=True)
    try:
        return await guild.create_text_channel(
            "📦・база-данных",
            category=cat_admin if isinstance(cat_admin, discord.CategoryChannel) else None,
            topic="Системная база учёток и войн (не удалять)",
            overwrites=overwrites,
            reason="VORDEX persistent DB channel"
        )
    except Exception as e:
        print(f"[!] Не удалось создать канал базы данных: {e}")
        return None


async def sync_db_from_discord(guild: discord.Guild):
    ch = await ensure_db_channel(guild)
    if not isinstance(ch, discord.TextChannel):
        return
    try:
        async for msg in ch.history(limit=10):
            for att in msg.attachments:
                if att.filename == "vordex_db.json":
                    raw = await att.read()
                    db = json.loads(raw.decode("utf-8"))
                    if isinstance(db.get("accounts"), dict):
                        save_json(ACCOUNTS_PATH, db["accounts"])
                    if isinstance(db.get("wars"), dict):
                        save_json(WARS_PATH, db["wars"])
                    if isinstance(db.get("submissions"), dict):
                        save_json(SUBMISSIONS_PATH, db["submissions"])
                    print(f"[DB] Загружено из Discord: учёток={len(db.get('accounts', {}))}, войн={len(db.get('wars', {}))}")
                    return
    except Exception as e:
        print(f"[DB] Ошибка загрузки из Discord: {e}")


async def backup_db_to_discord(bot_ref: commands.Bot):
    if not bot_ref.guilds:
        return
    ch = await ensure_db_channel(bot_ref.guilds[0])
    if not isinstance(ch, discord.TextChannel):
        return
    db = {
        "accounts": load_json(ACCOUNTS_PATH, {}),
        "wars": load_json(WARS_PATH, {}),
        "submissions": load_json(SUBMISSIONS_PATH, {}),
    }
    payload = json.dumps(db, indent=2, ensure_ascii=False).encode("utf-8")
    try:
        file = discord.File(io.BytesIO(payload), filename="vordex_db.json")
        # Пробуем обновить последнее сообщение бота, чтобы не спамить в канал
        async for msg in ch.history(limit=5):
            if msg.author.id == bot_ref.user.id and msg.attachments:
                await msg.edit(content=f"🔄 Обновлено: <t:{int(datetime.now(timezone.utc).timestamp())}:R>", attachments=[file])
                return
        await ch.send(content="📦 База данных VORDEX", file=file)
    except Exception as e:
        print(f"[DB] Ошибка сохранения в Discord: {e}")


async def apply_safe_permissions(guild: discord.Guild):
    role_owner = find_role(guild, "главнокомандующий")
    role_admin = find_role(guild, "админ")
    role_mod = find_role(guild, "модератор")
    role_player = find_role(guild, "игрок")

    # 1. Базовые права @everyone (никому не разрешаем @everyone/@here)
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

    # 2. ИНФОРМАЦИЯ — видят все (новички без роли тоже!), писать могут ТОЛЬКО админы/владелец
    info_ow = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True, send_messages=False, send_messages_in_threads=False,
            create_public_threads=False, create_private_threads=False,
            add_reactions=True, read_message_history=True
        )
    }
    if role_player:
        info_ow[role_player] = discord.PermissionOverwrite(
            view_channel=True, send_messages=False, send_messages_in_threads=False,
            create_public_threads=False, create_private_threads=False,
            add_reactions=True, read_message_history=True
        )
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

    # 3. ПОЛИТИКА И ДИПЛОМАТИЯ — скрыта до принятия правил; с ролью Игрок только чтение + ветки/реакции
    pub_ow = {
        guild.default_role: discord.PermissionOverwrite(view_channel=False)
    }
    if role_player:
        pub_ow[role_player] = discord.PermissionOverwrite(
            view_channel=True, send_messages=False, create_public_threads=False,
            send_messages_in_threads=True, add_reactions=True, read_message_history=True,
            mention_everyone=False
        )
    for r in (role_owner, role_admin):
        if r:
            pub_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True, manage_threads=True)
    if role_mod:
        pub_ow[role_mod] = discord.PermissionOverwrite(view_channel=True, manage_messages=True, manage_threads=True)

    cat_pol = find_channel(guild, "политика")
    if isinstance(cat_pol, discord.CategoryChannel):
        await cat_pol.edit(overwrites=pub_ow, reason="VORDEX perms sync")
        for ch in cat_pol.channels:
            await ch.edit(overwrites=pub_ow, reason="VORDEX perms sync")

    # 4. ФОРУМЫ, ОБЩЕНИЕ, ГОЛОСОВЫЕ — скрыты до принятия правил; с ролью Игрок полный доступ
    member_ow = {
        guild.default_role: discord.PermissionOverwrite(view_channel=False)
    }
    if role_player:
        member_ow[role_player] = discord.PermissionOverwrite(
            view_channel=True, send_messages=True, create_public_threads=True,
            send_messages_in_threads=True, add_reactions=True, read_message_history=True,
            connect=True, speak=True, stream=True, mention_everyone=False
        )
    for r in (role_owner, role_admin):
        if r:
            member_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True, manage_threads=True)
    if role_mod:
        member_ow[role_mod] = discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True, manage_threads=True, mute_members=True, move_members=True)

    for cat_kw in ("форум", "общение", "голосовые"):
        cat = find_channel(guild, cat_kw)
        if isinstance(cat, discord.CategoryChannel):
            await cat.edit(overwrites=member_ow, reason="VORDEX perms sync")
            for ch in cat.channels:
                if "голосования" in ch.name.lower():
                    await ch.edit(overwrites=pub_ow, reason="VORDEX perms sync")
                else:
                    await ch.edit(overwrites=member_ow, reason="VORDEX perms sync")

    # 5. Закрытая администрация
    admin_ow = {guild.default_role: discord.PermissionOverwrite(view_channel=False)}
    if role_player:
        admin_ow[role_player] = discord.PermissionOverwrite(view_channel=False)
    for r in (role_owner, role_admin, role_mod):
        if r:
            admin_ow[r] = discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True)
    cat_admin = find_channel(guild, "администрация")
    if isinstance(cat_admin, discord.CategoryChannel):
        await cat_admin.edit(overwrites=admin_ow, reason="VORDEX perms sync")
        for ch in cat_admin.channels:
            await ch.edit(overwrites=admin_ow, reason="VORDEX perms sync")

    await ensure_admin_requests_channel(guild)
    await ensure_db_channel(guild)


class AcceptRulesView(discord.ui.View):
    def __init__(self):
        super().__init__(timeout=None)

    @discord.ui.button(
        label="✅ Ознакомился с правилами (Получить роль Игрок)",
        style=discord.ButtonStyle.success,
        custom_id="vordex_accept_rules"
    )
    async def accept_rules(self, interaction: discord.Interaction, button: discord.ui.Button):
        await interaction.response.defer(ephemeral=True)
        guild = interaction.guild
        if guild is None:
            return
        role = find_role(guild, "игрок")
        if role is None:
            await interaction.followup.send("❌ Роль `🪖 Игрок` не найдена. Обратись к администрации.", ephemeral=True)
            return
        member = interaction.user
        if isinstance(member, discord.Member):
            if role in member.roles:
                await interaction.followup.send("✅ У тебя уже есть роль **🪖 Игрок**!", ephemeral=True)
                return
            try:
                await member.add_roles(role, reason="Принял правила сервера VORDEX")
                await interaction.followup.send("🎉 Правила приняты! Тебе выдана роль **🪖 Игрок** — все каналы открыты!", ephemeral=True)
                await send_log(guild, f"✅ **{member}** (`{member.id}`) принял правила и получил роль {role.name}.")
                ch_welcome = find_channel(guild, "общалка")
                if isinstance(ch_welcome, discord.TextChannel):
                    emb = discord.Embed(
                        title="🪖 Новый игрок на сервере VORDEX!",
                        description=f"Добро пожаловать, **{member.display_name}**! Правила приняты, удачной игры!",
                        colour=discord.Colour(0xE5B84B)
                    )
                    emb.set_thumbnail(url=member.display_avatar.url)
                    await ch_welcome.send(embed=emb, allowed_mentions=discord.AllowedMentions.none())
            except Exception as e:
                await interaction.followup.send(f"❌ Не удалось выдать роль: {e}", ephemeral=True)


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
    if sub.get("casus_belli"):
        emb.add_field(name="⚖️ Оправдание войны (Casus Belli)", value=sub["casus_belli"], inline=False)
    emb.add_field(name="✍️ Представитель", value=sub.get("author", "Дипломат"), inline=True)
    emb.set_footer(text="VORDEX • Дипломатический вестник")
    return emb


async def announce_war_in_news(guild: discord.Guild, war: dict, title_prefix: str = "⚔️ ОБЪЯВЛЕНИЕ ВОЙНЫ"):
    diplo_ch = find_channel(guild, "дипломатия")
    defender_mention = find_defender_mention(guild, war.get("defender_name", ""))
    ts = int(war.get("battle_start_ts", 0))
    end_ts = int(war.get("battle_end_ts", ts + 7200))

    emb = discord.Embed(
        title=f"{title_prefix}: {war.get('attacker_name')} → {war.get('defender_name')}",
        description=f"**Оправдание войны (Casus Belli):**\n> {war.get('casus_belli', 'Указано в дипломатической ноте')}",
        colour=discord.Colour(0xEF4444),
        timestamp=datetime.now(timezone.utc)
    )
    emb.add_field(name="⚔️ Начало битвы", value=f"<t:{ts}:F> (<t:{ts}:R>)\n`{format_prague(ts)}`", inline=True)
    emb.add_field(name="⏳ Окончание (2 ч.)", value=f"<t:{end_ts}:t>\n`{format_prague(end_ts)}`", inline=True)
    emb.add_field(
        name="🏰 Правила штурма",
        value="Во время битвы на территориях обеих стран включаются взрывы, ломание блоков, взаимодействия и PvP.\n"
              "Захват чанка Флагом: **5 мин** | Столицы: **30 мин** (при захвате столицы — **радиус 10 чанков**!).",
        inline=False
    )
    emb.set_footer(text=f"VORDEX • Дипломатический вестник | ID: {war.get('id')}")

    allow_user_ping = discord.AllowedMentions(everyone=False, roles=False, users=True)
    content_msg = f"🚨 Внимание, {defender_mention}! Вашей державе объявлена война!"

    if isinstance(diplo_ch, discord.TextChannel):
        try:
            await diplo_ch.send(content=content_msg, embed=emb, allowed_mentions=allow_user_ping)
        except Exception as e:
            print(f"[!] Ошибка публикации новости о войне в {diplo_ch.name}: {e}")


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
    target_kw = "мировая-пресса" if stype == "press" else "дипломатия"
    target_ch = find_channel(guild, target_kw)
    if target_ch is None:
        return False, f"Канал {target_kw} не найден"

    pub_embed = build_public_embed(sub)
    no_ping = discord.AllowedMentions.none()
    is_war_decl = (stype == "diplomacy" and sub.get("note_type") == "Объявление войны")
    if isinstance(target_ch, discord.TextChannel) and not is_war_decl:
        await target_ch.send(embed=pub_embed, allowed_mentions=no_ping)

    # Если это Объявление войны — назначаем битву на завтра 18:00 (Прага) и пингуем в #дипломатия
    if is_war_decl:
        start_ts = next_day_18_prague_ts()
        war_id = uuid.uuid4().hex[:8]
        war = {
            "id": war_id,
            "attacker_name": sub.get("from_nation", "?"),
            "attacker_tag": sub.get("from_tag", ""),
            "defender_name": sub.get("to_nation", "?"),
            "casus_belli": sub.get("casus_belli") or sub.get("content", ""),
            "battle_start_ts": start_ts,
            "battle_end_ts": start_ts + 7200,
            "status": "scheduled",
            "created_at": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M"),
        }
        wars = load_json(WARS_PATH, {})
        wars[war_id] = war
        save_json(WARS_PATH, wars)
        await announce_war_in_news(guild, war)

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
            return SESSIONS.get(auth[7:].strip())
        return None

    async def start_http_api():
        app = web.Application()
        cors = {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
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
            password = str(body.get("password", "")).strip()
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
            acc_key = next((k for k in accounts if k.lower() == username.lower()), None)
            acc = accounts.get(acc_key) if acc_key else None
            if acc and verify_password(password, acc.get("password_hash", "")):
                tok = secrets.token_urlsafe(24)
                SESSIONS[tok] = {"role": "leader", "username": acc_key}
                safe_acc = {
                    "username": acc_key,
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
            body = await request.json()
            action = body.get("action", "create")
            username = str(body.get("username", "")).strip()
            accounts = load_json(ACCOUNTS_PATH, {})

            if action == "delete":
                if username in accounts:
                    del accounts[username]
                    save_json(ACCOUNTS_PATH, accounts)
                    await backup_db_to_discord(bot)
                return web.json_response({"ok": True}, headers=cors)

            password = str(body.get("password", "")).strip()
            nation_name = str(body.get("nation_name", "")).strip()
            nation_tag = str(body.get("nation_tag", "")).strip().upper()[:5]
            discord_name = str(body.get("discord_name", "")).strip()
            if not username or not password or not nation_name:
                return web.json_response({"ok": False, "error": "Заполни логин, пароль и державу"}, status=400, headers=cors)

            accounts[username] = {
                "password_hash": hash_password(password),
                "nation_name": nation_name,
                "nation_tag": nation_tag,
                "discord_name": discord_name,
                "created_at": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M"),
            }
            save_json(ACCOUNTS_PATH, accounts)
            await backup_db_to_discord(bot)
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
                return web.json_response({"ok": False, "error": "Бот не подключён"}, status=503, headers=cors)
            body = await request.json()
            ok, msg = await process_submission_decision(bot.guilds[0], str(body.get("id", "")), bool(body.get("approve")), f"Admin ({sess['username']})")
            return web.json_response({"ok": ok, "message": msg}, status=200 if ok else 400, headers=cors)

        async def handle_wars_get(request):
            now_ts = int(datetime.now(timezone.utc).timestamp())
            wars = load_json(WARS_PATH, {})
            changed = False
            result = []
            for wid, w in wars.items():
                st = w.get("status", "scheduled")
                start_ts = int(w.get("battle_start_ts", 0))
                end_ts = int(w.get("battle_end_ts", 0))
                if st == "scheduled" and start_ts <= now_ts < end_ts:
                    w["status"] = "active"
                    changed = True
                elif st in ("scheduled", "active") and now_ts >= end_ts:
                    w["status"] = "finished"
                    changed = True
                if w.get("status") in ("scheduled", "active"):
                    item = dict(w)
                    item["prague_time"] = format_prague(start_ts)
                    result.append(item)
            if changed:
                save_json(WARS_PATH, wars)
            return web.json_response({"ok": True, "now_ts": now_ts, "wars": result}, headers=cors)

        async def handle_admin_war(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            body = await request.json()
            war_id = str(body.get("id", ""))
            action = str(body.get("action", ""))
            wars = load_json(WARS_PATH, {})
            war = wars.get(war_id)
            if not war:
                return web.json_response({"ok": False, "error": "Война не найдена"}, status=404, headers=cors)

            now_ts = int(datetime.now(timezone.utc).timestamp())
            diplo_ch = find_channel(bot.guilds[0], "дипломатия") if bot.guilds else None

            if action == "shift_hours":
                delta = int(body.get("hours", 1)) * 3600
                war["battle_start_ts"] = int(war["battle_start_ts"]) + delta
                war["battle_end_ts"] = int(war["battle_start_ts"]) + 7200
                war["status"] = "scheduled"
                save_json(WARS_PATH, wars)
                if isinstance(diplo_ch, discord.TextChannel):
                    ts = war["battle_start_ts"]
                    await diplo_ch.send(
                        f"🕒 **Перенос битвы ({war['attacker_name']} vs {war['defender_name']}):**\n"
                        f"Новое время: <t:{ts}:F> (`{format_prague(ts)}`)",
                        allowed_mentions=discord.AllowedMentions.none()
                    )
                return web.json_response({"ok": True, "message": "Время битвы перенесено"}, headers=cors)

            if action == "start_now":
                war["battle_start_ts"] = now_ts
                war["battle_end_ts"] = now_ts + 7200
                war["status"] = "active"
                save_json(WARS_PATH, wars)
                if isinstance(diplo_ch, discord.TextChannel):
                    await diplo_ch.send(
                        f"⚔️ **БИТВА НАЧАЛАСЬ (досрочно):** {war['attacker_name']} vs {war['defender_name']}!\n"
                        f"Защита территорий воюющих сторон снята на 2 часа.",
                        allowed_mentions=discord.AllowedMentions.none()
                    )
                return web.json_response({"ok": True, "message": "Битва запущена"}, headers=cors)

            if action == "finish":
                war["status"] = "finished"
                save_json(WARS_PATH, wars)
                if isinstance(diplo_ch, discord.TextChannel):
                    await diplo_ch.send(
                        f"🕊️ **БИТВА ЗАВЕРШЕНА:** {war['attacker_name']} vs {war['defender_name']}. Защита территорий восстановлена.",
                        allowed_mentions=discord.AllowedMentions.none()
                    )
                return web.json_response({"ok": True, "message": "Битва завершена"}, headers=cors)

            return web.json_response({"ok": False, "error": "Неизвестное действие"}, status=400, headers=cors)

        async def handle_war_event_from_mod(request):
            """Принимает события о войнах и захватах напрямую от Minecraft-мода и публикует в #дипломатия."""
            try:
                body = await request.json()
            except Exception:
                return web.json_response({"ok": False}, status=400, headers=cors)
            if not bot.guilds:
                return web.json_response({"ok": False}, status=503, headers=cors)
            diplo_ch = find_channel(bot.guilds[0], "дипломатия")
            msg_text = str(body.get("message", "")).strip()
            if msg_text and isinstance(diplo_ch, discord.TextChannel):
                await diplo_ch.send(msg_text, allowed_mentions=discord.AllowedMentions.none())
            return web.json_response({"ok": True}, headers=cors)

        async def handle_nations_get(request):
            accounts = load_json(ACCOUNTS_PATH, {})
            mc_nations = load_json(MC_NATIONS_PATH, [])
            nations = []
            seen = set()
            for v in accounts.values():
                name = str(v.get("nation_name", "")).strip()
                tag = str(v.get("nation_tag", "")).strip()
                label = f"[{tag}] {name}" if tag else name
                if name and label not in seen:
                    seen.add(label)
                    nations.append({"name": name, "tag": tag, "label": label})
            for v in mc_nations:
                if not isinstance(v, dict):
                    continue
                name = str(v.get("name", "")).strip()
                tag = str(v.get("tag", "")).strip()
                label = f"[{tag}] {name}" if tag else name
                if name and label not in seen:
                    seen.add(label)
                    nations.append({"name": name, "tag": tag, "label": label})
            return web.json_response({"ok": True, "nations": nations}, headers=cors)

        async def handle_nations_sync(request):
            try:
                body = await request.json()
            except Exception:
                return web.json_response({"ok": False}, status=400, headers=cors)
            items = body.get("nations")
            if isinstance(items, list):
                save_json(MC_NATIONS_PATH, items)
            return web.json_response({"ok": True}, headers=cors)

        async def handle_submit(request):
            try:
                payload = await request.json()
            except Exception:
                return web.json_response({"ok": False, "error": "Invalid JSON"}, status=400, headers=cors)

            stype = payload.get("type")
            if stype not in ("press", "diplomacy"):
                return web.json_response({"ok": False, "error": "Доступны только пресса и дипломатия"}, status=400, headers=cors)

            sess = get_session(request)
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
                    payload["from_tag"] = tag
                    payload["author"] = acc.get("discord_name") or sess["username"]

            if not bot.guilds:
                return web.json_response({"ok": False, "error": "Бот не подключён"}, status=503, headers=cors)

            guild = bot.guilds[0]
            req_ch = await ensure_admin_requests_channel(guild)
            if req_ch is None:
                return web.json_response({"ok": False, "error": "Канал заявок не найден"}, status=500, headers=cors)

            sub_id = uuid.uuid4().hex[:10]
            payload["id"] = sub_id
            payload["status"] = "pending"
            payload["created_at"] = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M")

            type_labels = {"press": "📰 Мировая пресса", "diplomacy": "🕊️ Дипломатия"}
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

        async def handle_admin_fix_perms(request):
            sess = get_session(request)
            if not sess or sess["role"] != "admin":
                return web.json_response({"ok": False, "error": "Требуется вход админа"}, status=403, headers=cors)
            if not bot.guilds:
                return web.json_response({"ok": False, "error": "Бот не подключён"}, status=503, headers=cors)
            await apply_safe_permissions(bot.guilds[0])
            return web.json_response({"ok": True, "message": "Права каналов и скрытие до принятия правил применены!"}, headers=cors)

        for path in ("/api/submit", "/api/login", "/api/me", "/api/nations", "/api/nations/sync", "/api/admin/accounts", "/api/admin/submissions", "/api/admin/moderate", "/api/admin/fix_perms", "/api/wars", "/api/admin/war", "/api/war/event"):
            app.router.add_route("OPTIONS", path, handle_options)

        app.router.add_get("/health", handle_health)
        app.router.add_post("/api/login", handle_login)
        app.router.add_get("/api/me", handle_me)
        app.router.add_get("/api/nations", handle_nations_get)
        app.router.add_post("/api/nations/sync", handle_nations_sync)
        app.router.add_get("/api/admin/accounts", handle_admin_accounts_get)
        app.router.add_post("/api/admin/accounts", handle_admin_accounts_post)
        app.router.add_get("/api/admin/submissions", handle_admin_submissions_get)
        app.router.add_post("/api/admin/moderate", handle_admin_moderate)
        app.router.add_post("/api/admin/fix_perms", handle_admin_fix_perms)
        app.router.add_get("/api/wars", handle_wars_get)
        app.router.add_post("/api/admin/war", handle_admin_war)
        app.router.add_post("/api/war/event", handle_war_event_from_mod)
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
            await sync_db_from_discord(g)
            await apply_safe_permissions(g)
        try:
            await bot.tree.sync()
        except Exception:
            pass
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
        # Не выдаём роль Игрок сразу — игрок должен нажать кнопку принятия правил в #правила-сервера!
        await send_log(member.guild, f"➕ Зашёл новый участник: **{member}** (`{member.id}`). Ожидает подтверждения правил.")

    @bot.event
    async def on_member_remove(member: discord.Member):
        await send_log(member.guild, f"➖ Покинул сервер: **{member}** (`{member.id}`).")

    @bot.event
    async def on_message_delete(message: discord.Message):
        if message.guild is None or message.author.bot:
            return
        content = message.content[:500] if message.content else "[вложение/embed]"
        await send_log(message.guild, f"🗑️ Удалено сообщение от **{message.author}** в {message.channel.mention}:\n> {content}")

    return bot


if __name__ == "__main__":
    token = os.environ.get("DISCORD_TOKEN", "").strip()
    if not token:
        print("=== VORDEX Бот (24/7 + Учётки + Войны) ===")
        token = input("Вставь токен Discord-бота и нажми Enter: ").strip()
    if not token:
        sys.exit(1)
    try:
        create_bot(enable_members=True).run(token)
    except discord.errors.PrivilegedIntentsRequired:
        create_bot(enable_members=False).run(token)
