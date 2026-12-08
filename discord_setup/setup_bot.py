import asyncio
import json
import os
import sys
import discord
from discord.ext import commands

CONFIG_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "bot_config.json")

intents = discord.Intents.default()
intents.guilds = True

bot = commands.Bot(command_prefix="!", intents=intents)

# === ТЕКСТЫ ДЛЯ КАНАЛОВ ===

NEWS_TEXT = """# 🌍 ПЕРЕЗАПУСК VORDEX — ПОЛИТИКА × ИНДУСТРИЯ × ВОЙНА

Мы полностью переосмыслили концепцию сервера и выходим на новый уровень!

**VORDEX** теперь — это **военно-политический и индустриальный Minecraft-сервер (Forge 1.20.1)**, где судьбу мира решают заводы, дипломатия, ресурсы и современное вооружение.

### 🔥 Что вас ждёт:
> 🏛️ **Государства и политика (PolitMod)** — создавайте собственные страны, загружайте свой **флаг**, выбирайте цвет на карте и захватывайте территории (**100 чанков + 250 за каждого жителя**).
> ⚙️ **Тяжёлая индустрия и ядерная энергетика (Create + Nuclear)** — стройте сложные производственные линии, перерабатывайте руду и запускайте ядерные реакторы.
> 🪖 **Современное вооружение и техника (Superb Warfare)** — производите на военных заводах бронетехнику, вертолёты, артиллерию и стрелковое оружие.
> 💰 **Живая экономика** — казна государства, городские склады, налоги, скупщик ресурсов с ежедневными бонусами и торговля между странами.

📌 Вся информация по входу уже в канале **как-зайти**, а правила — в **правила-сервера**.
Скоро увидимся на поле боя и в залах переговоров!"""

DEVBLOG_TEXT = """# 🛠️ DEVBLOG #1 — НОВАЯ ЭРА VORDEX

Работа над обновлением сервера идёт полным ходом:
- ✅ Внедрён собственный политический мод **PolitMod** (нации, приваты чанков, дипломатия, экономика).
- ✅ Добавлен **Скупщик** ресурсов (ваниль + Create + Nuclear + Superb Warfare) с ежедневным бонусом **×1.5**.
- ✅ Добавлена **загрузка кастомных флагов** при создании государства и расширена палитра до **24 цветов**.
- ✅ Лимиты территорий настроены под масштабную игру: **100 чанков база + 250 за каждого участника**.
- ✅ Подключена сборка индустрии, ядерной энергетики и современной техники **Superb Warfare**.

Следите за обновлениями здесь!"""

HOW_TO_JOIN_TEXT = """# 🚀 КАК НАЧАТЬ ИГРАТЬ НА VORDEX

### 1. Требования
- **Версия:** Minecraft `1.20.1` (`Forge 47.4.29`)
- **Память (RAM):** рекомендуется выделить `6–8 ГБ` в настройках лаунчера.

### 2. Установка сборки
1. Скачай актуальную сборку модов: **[ССЫЛКА НА СБОРКУ / ЛАУНЧЕР]**
2. Распакуй / установи её в свой лаунчер (или через XLauncher).
3. Зайди в игру и добавь наш сервер:
   - **IP-адрес:** `[IP СЕРВЕРА]`

### 3. Первые шаги на сервере
- Нажми клавишу меню политики (или введи `/polit`), чтобы открыть панель государства.
- Проверь баланс командой `/pc` (или `/polit bal`).
- Прочитай правила и гайд по PolitMod перед основанием государства.

> ❓ Возникли ошибки или краши при запуске? Создай тему в разделе **помощь** и прикрепи файл `latest.log`."""

DISCORD_RULES_TEXT = """# 📜 ПРАВИЛА DISCORD-СЕРВЕРА VORDEX

**1. Уважение и адекватность**
- Запрещены прямые оскорбления, травля, разжигание ненависти на почве национальности, религии или политики в реальном мире.
- Политические конфликты и RP-вражда **остаются внутри игры** — не переносите их на личности в реальности.

**2. Чистота чатов**
- Запрещён спам, флуд, массовый капс и бессмысленный пинг администрации.
- Используйте каналы по назначению (скрины — в **скриншоты**, торговлю — в **рынок**).

**3. Запрещённый контент и безопасность**
- Запрещён NSFW/18+ контент, шок-контент, реклама сторонних серверов и фишинговые ссылки.
- Запрещена продажа/покупка игровых предметов, валюты или услуг за реальные деньги (**RMT**), доксинг, а также перенос реальной политики на личности игроков.

**4. Никнеймы и поведение в голосе**
- Желательно, чтобы ник в Discord совпадал с вашим игровым ником (или содержал тег страны, например `[TAG] Nick`).
- Запрещено намеренно мешать в голосовых каналах (саундпады без согласия, крики).

> ⚠️ *Администрация оставляет за собой право выдать мут, кик или бан за попытки обхода правил.*"""

SERVER_RULES_BLOCKS = [
    """# ⚔️ ПРАВИЛА MINECRAFT-СЕРВЕРА VORDEX

## 1. Читы, баги и любые абузы
- **1.1. Читы и запрещённое ПО:** строго запрещены любые чит-клиенты, X-Ray, автоматические кликеры, макросы на стрельбу/добычу, барритон/боты и модификации, дающие нечестное преимущество. *(Разрешены только моды из официальной сборки проекта).*
- **1.2. Дюпы и багоюз:** запрещено любое копирование предметов, обход перезарядок, проход сквозь блоки багами и использование недоработок модов. Нашли баг — сразу пишите в **баг-репорты** (за подтверждённый баг полагается награда).
- **1.3. Запрет абуза экономики и Скупщика:** запрещено использовать багованные фермы, дюпнутые ресурсы или уязвимости модов для накрутки `PolitCoins`, а также передавать стартовые монеты с твинков.
- **1.4. Мультиаккаунты (Твинки):** строго запрещено создавать дополнительные аккаунты ради увеличения лимита чанков (`+250` за игрока), фарма стартового баланса, обхода банов или накрутки онлайна.""",

    """## 2. Государства, приваты и территории
- **2.1. Блокировка границ (Chunk-blocking):** запрещено специально приватить «змейкой» или кольцом чужую территорию, чтобы заблокировать развитие другой страны.
- **2.2. Спам-приваты:** запрещено хаотично разбрасывать одиночные приваты по всей карте и около спавна без реальных построек или границ государства.
- **2.3. Чужие постройки:** запрещено приватить уже построенные базы, шахты и фермы других игроков без их явного согласия.
- **2.4. Твинко-страны и «неприкасаемые склады»:** запрещено создавать фиктивные нации-пустышки для хранения техники/лута в обход правил войны или выходить/перезаходить в страну ради сброса статуса войны.
- **2.5. Воровство и гриф внутри страны:** если лидер сам выдал права участнику и тот слил склад/казну — это внутренний риск нации, но массовое намеренное вредительство (слив приватов/взрыв базы союзников из-за личной ссоры OOC) может быть откачено администрацией.""",

    """## 3. Война, PvP, техника и ядерная энергетика
- **3.1. Выход в бою (Combat Log) и сейв-абуз:** запрещено выходить с сервера или телепортироваться на спавн/дом во время активного PvP или обстрела, чтобы спасти лут или технику.
- **3.2. Абуз безопасных зон и нейтралов:** запрещено вести огонь с территории спавна/мирных зон, а также прикрываться нейтральным статусом для разведки или обстрела воюющих сторон.
- **3.3. Оформление войн:** крупные военные конфликты, осады и ультиматумы фиксируются в канале **дипломатия** — это защищает стороны от спорных разборов. Запрещён бессмысленный кемп точек возрождения (Spawn-killing).
- **3.4. Бессмысленный гриф ландшафта:** запрещено ковровыми бомбардировками или артиллерией просто превращать в кратеры пустую карту и окрестности спавна без военной цели.
- **3.5. Ядерная безопасность (Create Nuclear / New Age):** запрещено намеренно взрывать/перегревать реакторы с целью радиационного заражения спавна, нейтральных городов или чужих баз в мирное время.""",

    """## 4. Производительность сервера и торговля
- **4.1. Лаг-машины и нагрузка на TPS:** запрещены лаг-машины, огромные зацикленные фермы без отключения, скопление сотен мобов в 1 чанке и механизмы Create, выбрасывающие тысячи предметов на землю. Администрация вправе снести источник лагов без предупреждения.
- **4.2. Честная торговля:** обман при зафиксированных в **рынок** сделках и торговля за реальные деньги (**RMT**) строго запрещены и наказываются баном с обнулением баланса.

> 🛡️ **Важно:** *Попытка найти «лазейку» в формулировке правил расценивается как нарушение. Администрация оставляет за собой право откатить последствия любого абуза и выбрать меру наказания (предупреждение, штраф казны, снос привата, временный или вечный бан).*"""
]

POLITMOD_GUIDE_TEXT = """# 📖 КРАТКИЙ ГАЙД ПО POLITMOD

### 🏛️ Создание страны и флаг
1. Открой меню командой `/polit`.
2. Введи **название**, **тег** (до 5 символов) и выбери цвет из **24 оттенков**.
3. Нажми **«Флаг PNG»**, чтобы загрузить свой собственный флаг (`.png` / `.jpg`, автоматически сожмётся в `32×20`).
4. Базовый лимит территории: **100 чанков + 250 за каждого нового участника**!

### 💰 Экономика и Скупщик
- **PolitCoins (PC)** — основная валюта сервера.
- В меню `/polit` есть вкладка **«Скупщик»** — там можно продавать руды, слитки и ресурсы из модов (включая Create, Nuclear и Superb Warfare) прямо из инвентаря.
- Каждый игровой день один случайный ресурс становится **Товаром дня (×1.5 к цене)**!

### 🏗️ Здания, шахты и военные заводы
- Во вкладке **«Здания»** можно строить административные и экономические постройки, а также шахты и плавильни для пассивной добычи.
- **Военные заводы** позволяют заказывать патроны, бронетехнику и вертолёты из **Superb Warfare** за ресурсы со склада города и `PC`.

### ⌨️ Основные команды
- `/polit` — открыть главное меню государства
- `/pc` — проверить личный баланс
- `/polit pay <игрок> <сумма>` — перевести монеты игроку
- `/polit deposit <сумма>` — пополнить казну страны"""


async def create_forum_or_text(guild: discord.Guild, name: str, category: discord.CategoryChannel, topic: str, overwrites=None):
    try:
        return await guild.create_forum(name=name, category=category, topic=topic, overwrites=overwrites or {})
    except Exception:
        return await guild.create_text_channel(name=name, category=category, topic=topic, overwrites=overwrites or {})


@bot.event
async def on_ready():
    print("==========================================")
    print(f"Бот запущен как: {bot.user} (ID: {bot.user.id})")
    if not bot.guilds:
        print("ОШИБКА: Бот не добавлен ни на один сервер!")
        return

    print("Доступные серверы:")
    for idx, g in enumerate(bot.guilds, 1):
        print(f"  [{idx}] {g.name} (ID: {g.id}, участников: {g.member_count})")

    loop = asyncio.get_running_loop()
    if len(bot.guilds) == 1:
        target = bot.guilds[0]
        ans = await loop.run_in_executor(None, lambda: input(f"\nПересобрать сервер '{target.name}'? Введи YES и нажми Enter: ").strip())
        if ans.upper() != "YES":
            print("Отменено.")
            await bot.close()
            return
    else:
        raw = await loop.run_in_executor(None, lambda: input("\nВведи номер сервера для пересборки: ").strip())
        try:
            target = bot.guilds[int(raw) - 1]
        except Exception:
            print("Неверный номер. Отмена.")
            await bot.close()
            return

    await rebuild_guild(target)
    await bot.close()


async def rebuild_guild(guild: discord.Guild):
    print(f"[1/5] Начинаю пересборку сервера: {guild.name}")
    old_channels = list(guild.channels)
    bot_member = guild.me

    # 1. Удаляем старые роли (кроме @everyone, управляемых ботами/бустами и тех, что выше роли бота)
    print("[2/5] Очищаю старые роли и создаю новые...")
    for role in list(guild.roles):
        if role.is_default() or role.managed or role >= bot_member.top_role:
            continue
        try:
            await role.delete(reason="VORDEX rebuild")
            await asyncio.sleep(0.2)
        except Exception as e:
            print(f"  Пропущена роль {role.name}: {e}")

    # Настраиваем базовые права @everyone (запрещаем пинговать @everyone/@here обычным игрокам)
    try:
        base_perms = discord.Permissions(
            view_channel=True,
            read_message_history=True,
            send_messages=True,
            send_messages_in_threads=True,
            create_public_threads=True,
            embed_links=True,
            attach_files=True,
            add_reactions=True,
            use_external_emojis=True,
            connect=True,
            speak=True,
            stream=True,
            use_voice_activation=True,
            change_nickname=True,
            mention_everyone=False
        )
        await guild.default_role.edit(permissions=base_perms, reason="VORDEX setup")
    except Exception as e:
        print(f"  Не удалось обновить права @everyone: {e}")

    # Создаём роли сверху вниз
    role_owner = await guild.create_role(
        name="👑 Главнокомандующий",
        colour=discord.Colour(0xE5B84B),
        hoist=True,
        permissions=discord.Permissions(administrator=True),
        reason="VORDEX setup"
    )
    role_admin = await guild.create_role(
        name="🛡️ Админ",
        colour=discord.Colour(0xEF4444),
        hoist=True,
        permissions=discord.Permissions(administrator=True),
        reason="VORDEX setup"
    )
    role_mod = await guild.create_role(
        name="⚖️ Модератор",
        colour=discord.Colour(0x3B82F6),
        hoist=True,
        permissions=discord.Permissions(
            manage_messages=True,
            manage_threads=True,
            kick_members=True,
            ban_members=True,
            moderate_members=True,
            mute_members=True,
            deafen_members=True,
            move_members=True,
            manage_nicknames=True
        ),
        reason="VORDEX setup"
    )
    role_leader = await guild.create_role(
        name="🏛️ Лидер державы",
        colour=discord.Colour(0xF59E0B),
        hoist=True,
        mentionable=True,
        reason="VORDEX setup"
    )
    role_engineer = await guild.create_role(
        name="⚙️ Инженер",
        colour=discord.Colour(0x10B981),
        hoist=True,
        reason="VORDEX setup"
    )
    role_citizen = await guild.create_role(
        name="🪖 Игрок",
        colour=discord.Colour(0x94A3B8),
        hoist=False,
        reason="VORDEX setup"
    )

    # Выдаём роль владельцу
    try:
        owner = guild.get_member(guild.owner_id) or await guild.fetch_member(guild.owner_id)
        if owner:
            await owner.add_roles(role_owner, reason="VORDEX setup")
    except Exception:
        pass

    # Права для инфо-каналов (только чтение для игроков)
    info_overwrites = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True,
            send_messages=False,
            send_messages_in_threads=False,
            create_public_threads=False,
            create_private_threads=False,
            add_reactions=True,
            read_message_history=True
        ),
        role_mod: discord.PermissionOverwrite(view_channel=True, manage_messages=True),
        role_admin: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
        role_owner: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
    }

    # Права для общих категорий (запрет @everyone/@here пингов и модерация тредов)
    general_overwrites = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True,
            send_messages=True,
            mention_everyone=False,
            read_message_history=True
        ),
        role_mod: discord.PermissionOverwrite(view_channel=True, manage_messages=True, manage_threads=True),
        role_admin: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
        role_owner: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
    }

    # Права для голосований (игроки могут голосовать реакциями и писать в ветках)
    poll_overwrites = {
        guild.default_role: discord.PermissionOverwrite(
            view_channel=True,
            send_messages=False,
            send_messages_in_threads=True,
            add_reactions=True,
            read_message_history=True
        ),
        role_mod: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
        role_admin: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
        role_owner: discord.PermissionOverwrite(view_channel=True, send_messages=True, manage_messages=True),
    }

    # Права для закрытого админ-блока
    admin_overwrites = {
        guild.default_role: discord.PermissionOverwrite(view_channel=False),
        role_mod: discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True),
        role_admin: discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True),
        role_owner: discord.PermissionOverwrite(view_channel=True, send_messages=True, read_message_history=True),
    }

    # 2. Создаём категории и каналы
    print("[3/5] Создаю категории и каналы...")
    cat_info = await guild.create_category("📌 ИНФОРМАЦИЯ", overwrites=info_overwrites)
    ch_news = await guild.create_text_channel("📢・новости", category=cat_info, topic="Официальные новости проекта VORDEX, вайпы и обновления", overwrites=info_overwrites)
    ch_devblog = await guild.create_text_channel("🛠️・devblog", category=cat_info, topic="Дневник разработки сервера, модов и баланса", overwrites=info_overwrites)
    ch_join = await guild.create_text_channel("🚀・как-зайти", category=cat_info, topic="Версия игры, сборка модов, IP-адрес и первые шаги", overwrites=info_overwrites)
    ch_rules_dc = await guild.create_text_channel("📜・правила-discord", category=cat_info, topic="Правила общения в Discord-сервере VORDEX", overwrites=info_overwrites)
    ch_rules_mc = await guild.create_text_channel("⚔️・правила-сервера", category=cat_info, topic="Правила игры на сервере Minecraft, войн и приватов", overwrites=info_overwrites)
    ch_guide = await guild.create_text_channel("📖・гайд-politmod", category=cat_info, topic="Краткое руководство по PolitMod, флагам, заводам и скупщику", overwrites=info_overwrites)

    cat_pol = await guild.create_category("🏛️ ПОЛИТИКА И ДИПЛОМАТИЯ", overwrites=general_overwrites)
    await create_forum_or_text(guild, "🌍・реестр-держав", cat_pol, "Карточки стран, флаги, состав и границы", overwrites=general_overwrites)
    await guild.create_text_channel("🕊️・дипломатия", category=cat_pol, topic="Союзы, торговые пакты, ультиматумы и объявления войн", overwrites=general_overwrites)
    await guild.create_text_channel("📰・мировая-пресса", category=cat_pol, topic="RP-газеты, хроники войн и заявления правительств", overwrites=general_overwrites)

    cat_forums = await guild.create_category("📋 ФОРУМЫ И ПОДДЕРЖКА", overwrites=general_overwrites)
    await create_forum_or_text(guild, "💡・идеи", cat_forums, "Предложения по модам, экономике и балансу", overwrites=general_overwrites)
    await create_forum_or_text(guild, "🆘・помощь", cat_forums, "Вопросы по запуску сборки и игровым механикам", overwrites=general_overwrites)
    await create_forum_or_text(guild, "🐛・баг-репорты", cat_forums, "Отчёты об ошибках, крашах и дюпах", overwrites=general_overwrites)
    await create_forum_or_text(guild, "💰・рынок", cat_forums, "Торговля ресурсами, техникой и контрактами", overwrites=general_overwrites)

    cat_chat = await guild.create_category("💬 ОБЩЕНИЕ", overwrites=general_overwrites)
    ch_general = await guild.create_text_channel("💬・общалка", category=cat_chat, topic="Свободное общение игроков VORDEX", overwrites=general_overwrites)
    await guild.create_text_channel("📊・голосования", category=cat_chat, topic="Опросы и голосования по развитию проекта", overwrites=poll_overwrites)
    await guild.create_text_channel("📸・скриншоты", category=cat_chat, topic="Базы, заводы, реакторы и боевая техника", overwrites=general_overwrites)
    await guild.create_text_channel("🤖・команды", category=cat_chat, topic="Канал для команд ботов и музыки", overwrites=general_overwrites)

    cat_voice = await guild.create_category("🔊 ГОЛОСОВЫЕ КАНАЛЫ", overwrites=general_overwrites)
    await guild.create_voice_channel("🔊 Штаб #1", category=cat_voice, overwrites=general_overwrites)
    await guild.create_voice_channel("🔊 Штаб #2", category=cat_voice, overwrites=general_overwrites)
    await guild.create_voice_channel("🔊 Переговорная", category=cat_voice, overwrites=general_overwrites)

    cat_admin = await guild.create_category("🔒 АДМИНИСТРАЦИЯ", overwrites=admin_overwrites)
    await guild.create_text_channel("🛡️・админ-чат", category=cat_admin, topic="Закрытый чат администрации и модераторов", overwrites=admin_overwrites)
    ch_logs = await guild.create_text_channel("📋・логи-сервера", category=cat_admin, topic="Автоматические логи входов, ролей и удалений сообщений", overwrites=admin_overwrites)

    # 3. Публикуем тексты в информационные каналы (полностью без пингов)
    print("[4/5] Заполняю информационные каналы текстами...")
    no_ping = discord.AllowedMentions.none()
    await ch_news.send(NEWS_TEXT, allowed_mentions=no_ping)
    await ch_devblog.send(DEVBLOG_TEXT, allowed_mentions=no_ping)
    await ch_join.send(HOW_TO_JOIN_TEXT, allowed_mentions=no_ping)
    await ch_rules_dc.send(DISCORD_RULES_TEXT, allowed_mentions=no_ping)
    for idx, block in enumerate(SERVER_RULES_BLOCKS):
        if idx == len(SERVER_RULES_BLOCKS) - 1:
            view = discord.ui.View(timeout=None)
            view.add_item(discord.ui.Button(
                label="✅ Ознакомился с правилами (Получить роль Игрок)",
                style=discord.ButtonStyle.success,
                custom_id="vordex_accept_rules"
            ))
            await ch_rules_mc.send(block, view=view, allowed_mentions=no_ping)
        else:
            await ch_rules_mc.send(block, allowed_mentions=no_ping)
        await asyncio.sleep(0.3)
    await ch_guide.send(POLITMOD_GUIDE_TEXT, allowed_mentions=no_ping)

    # Сохраняем конфигурацию для постоянного авто-бота vordex_bot.py
    cfg = {
        "guild_id": guild.id,
        "player_role_id": role_citizen.id,
        "welcome_channel_id": ch_general.id,
        "log_channel_id": ch_logs.id,
        "rules_channel_id": ch_rules_mc.id,
    }
    with open(CONFIG_PATH, "w", encoding="utf-8") as f:
        json.dump(cfg, f, indent=2, ensure_ascii=False)
    print("  Сохранена конфигурация для постоянного бота:", CONFIG_PATH)

    # 4. Удаляем все старые каналы
    print("[5/5] Удаляю старые каналы...")
    for ch in old_channels:
        try:
            await ch.delete(reason="VORDEX rebuild")
            await asyncio.sleep(0.25)
        except Exception as e:
            print(f"  Не удалось удалить {ch.name} (возможно системный канал сообщества): {e}")

    await ch_general.send("✅ Сервер **VORDEX** полностью пересобран! Отредактируй IP и ссылку на сборку в канале " + ch_join.mention)
    print("ГОТОВО! Сервер успешно переоформлен. Можешь закрыть это окно (Ctrl+C).")


if __name__ == "__main__":
    token = os.environ.get("DISCORD_TOKEN", "").strip()
    if not token:
        print("=== Автонастройка Discord-сервера VORDEX ===")
        token = input("Вставь токен Discord-бота и нажми Enter: ").strip()
    if not token:
        print("Токен не введён. Выход.")
        sys.exit(1)
    bot.run(token)
