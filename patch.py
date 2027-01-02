import re, os

MSG_FILE = "app/src/main/java/me/rerere/rikkahub/ui/components/message/ChatMessage.kt"
LIST_FILE = "app/src/main/java/me/rerere/rikkahub/ui/pages/chat/ChatList.kt"
MANIFEST_FILE = "app/src/main/AndroidManifest.xml"
TIME_TRANSFORMER_FILE = "app/src/main/java/me/rerere/rikkahub/data/ai/transformers/TimeReminderTransformer.kt"

# === 1. App name -> Tulpa ===
res_dir = "app/src/main/res"
name_count = 0
for root, dirs, files in os.walk(res_dir):
    for fname in files:
        if fname == "strings.xml":
            fpath = os.path.join(root, fname)
            with open(fpath, "r", encoding="utf-8") as f:
                c = f.read()
            new_c = re.sub(r'<string name="app_name">[^<]+</string>',
                           '<string name="app_name">Tulpa</string>', c)
            if new_c != c:
                with open(fpath, "w", encoding="utf-8") as f:
                    f.write(new_c)
                name_count += 1
print(f"[1] App name: patched {name_count} files")

# === 2. ChatMessage.kt 气泡样式 ===
with open(MSG_FILE, "r") as f:
    src = f.read()

if "import androidx.compose.foundation.BorderStroke" not in src:
    import_block = "import androidx.compose.foundation.BorderStroke\n"
    last_import = src.rfind("\nimport ")
    next_nl = src.find("\n", last_import + 1)
    src = src[:next_nl + 1] + import_block + src[next_nl + 1:]
    print("[2a] Imports added")

user_pattern = re.compile(
    r'([ \t]*)(Surface\(\s*'
    r'modifier\s*=\s*Modifier\.animateContentSize\(\),\s*'
    r'shape\s*=\s*RoundedCornerShape\(16\.dp\),\s*'
    r'color\s*=\s*MaterialTheme\.colorScheme\.primaryContainer\.copy\(alpha\s*=\s*settings\.displaySetting\.bubbleOpacity\),\s*'
    r'onClick\s*=\s*\{\s*onUserMessageClick\?\.invoke\(\)\s*\},?\s*'
    r'\)\s*\{)',
    re.DOTALL
)

def user_repl(m):
    indent = m.group(1)
    return (
        f"{indent}Surface(\n"
        f"{indent}onClick = {{ onUserMessageClick?.invoke() }},\n"
        f"{indent}    modifier = Modifier.animateContentSize(),\n"
        f"{indent}    shape = RoundedCornerShape(19.dp),\n"
        f"{indent}    color = Color(0xFFFCE5EB).copy(alpha = settings.displaySetting.bubbleOpacity),\n"
        f"{indent}    contentColor = Color(0xFFA36779),\n"
        f"{indent}    border = BorderStroke(1.dp, Color(0xFFF1C5D4)),\n"
        f"{indent}) {{"
    )

src, n = user_pattern.subn(user_repl, src)
print(f"[2b] User bubble: {'OK' if n > 0 else 'NOT FOUND'} ({n})")

ai_pattern = re.compile(
    r'([ \t]*)(Surface\(\s*'
    r'modifier\s*=\s*Modifier\.animateContentSize\(\),\s*'
    r'shape\s*=\s*RoundedCornerShape\(16\.dp\),\s*'
    r'color\s*=\s*MaterialTheme\.colorScheme\.surfaceContainerHigh\.copy\(alpha\s*=\s*settings\.displaySetting\.bubbleOpacity\),\s*'
    r'\)\s*\{)',
    re.DOTALL
)

def ai_repl(m):
    indent = m.group(1)
    return (
        f"{indent}Surface(\n"
        f"{indent}    modifier = Modifier.animateContentSize(),\n"
        f"{indent}    shape = RoundedCornerShape(19.dp),\n"
        f"{indent}    color = Color(0xFFFFFFFF).copy(alpha = settings.displaySetting.bubbleOpacity),\n"
        f"{indent}    contentColor = Color(0xFFA36779),\n"
        f"{indent}    border = BorderStroke(1.dp, Color(0xFFF1C5D4)),\n"
        f"{indent}) {{"
    )

src, n = ai_pattern.subn(ai_repl, src)
print(f"[2c] AI bubble: {'OK' if n > 0 else 'NOT FOUND'} ({n})")

with open(MSG_FILE, "w") as f:
    f.write(src)
print("[2] Bubble patches saved")

# === 3. ChatList spacing ===
with open(LIST_FILE, "r") as f:
    list_src = f.read()
list_src = list_src.replace(
    "verticalArrangement = Arrangement.spacedBy(12.dp),",
    "verticalArrangement = Arrangement.spacedBy(4.dp),"
)
with open(LIST_FILE, "w") as f:
    f.write(list_src)
print("[3] Spacing: OK")

# === 4. 时间注入：确保 TimeReminderTransformer 被启用 ===
if os.path.exists(TIME_TRANSFORMER_FILE):
    with open(TIME_TRANSFORMER_FILE, "r") as f:
        t_src = f.read()
    # 检查是否有 enabled = false之类的关闭开关，如果有就打开
    if "enabled = false" in t_src:
        t_src = t_src.replace("enabled = false", "enabled = true")
        with open(TIME_TRANSFORMER_FILE, "w") as f:
            f.write(t_src)
        print("[4] TimeReminderTransformer: enabled")
    else:
        print("[4] TimeReminderTransformer: already enabled or no switch found")
else:
    print("[4] TimeReminderTransformer: file not found, skipping")

# === 5. AndroidManifest.xml 注册主动消息 Service/Receiver ===
with open(MANIFEST_FILE, "r") as f:
    manifest = f.read()

receiver_tag = '''<receiver
            android:name=".data.service.ProactiveMessageReceiver"
            android:exported="false">
            <intent-filter>
                <action android:name="me.rerere.rikkahub.PROACTIVE_MESSAGE" />
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>'''


# Add proactive message permissions
perm_tags = """    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.USE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />"""

if "SCHEDULE_EXACT_ALARM" not in manifest:
    manifest = manifest.replace('<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />',
        perm_tags + '\n    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />')
    print("[5a] Manifest: added alarm permissions")

changed = False
if "ProactiveMessageReceiver" not in manifest:
    manifest = manifest.replace("</application>", receiver_tag + "\n    </application>")
    changed = True

if changed:
    with open(MANIFEST_FILE, "w") as f:
        f.write(manifest)
    print("[5] Manifest: registered Service and Receiver")
else:
    print("[5] Manifest: already registered")

# ===6. 自动启动主动消息 ===
APP_FILE = "app/src/main/java/me/rerere/rikkahub/RikkaHubApp.kt"
with open(APP_FILE, "r") as f:
    app_src = f.read()

schedule_call = "me.rerere.rikkahub.data.service.ProactiveMessageReceiver.schedule(this, 180, 180)\n"
trigger = "this.createNotificationChannel()"

if "ProactiveMessageReceiver.schedule" not in app_src and trigger in app_src:
    app_src = app_src.replace(
        trigger,
        trigger + "\n" + schedule_call
    )
    with open(APP_FILE, "w") as f:
        f.write(app_src)
    print("[6] Auto-start: injected")
else:
    print("[6] Auto-start: already injected or trigger not found")

print("\n=== All patches complete ===")

# === 7. UpdateChecker URL -> GitHub Releases ===
UPDATE_CHECKER_FILE = "app/src/main/java/me/rerere/rikkahub/utils/UpdateChecker.kt"
with open(UPDATE_CHECKER_FILE, "r") as f:
    uc_src = f.read()

old_url = 'private const val API_URL = "https://updates.rikka-ai.com/"'
new_url = 'private const val API_URL = "https://api.github.com/repos/K0UN1NMASC0/rikkahub/releases/latest"'

if old_url in uc_src:
    uc_src = uc_src.replace(old_url, new_url)

    # Also need to transform the GitHub release JSON to match UpdateInfo format
    # Replace the checkUpdate parsing logic
    old_parse = """json.decodeFromString<UpdateInfo>(response.body.string())"""
    new_parse = """run {
                        val raw = org.json.JSONObject(response.body.string())
                        val tagName = raw.optString("tag_name", "unknown")
                        val body = raw.optString("body", "")
                        val publishedAt = raw.optString("published_at", "")
                        val assets = raw.optJSONArray("assets") ?: org.json.JSONArray()
                        val downloads = mutableListOf<UpdateDownload>()
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.getString("name")
                            if (name.endsWith(".apk")) {
                                downloads.add(UpdateDownload(
                                    name = name,
                                    url = asset.getString("browser_download_url"),
                                    size = "${asset.getLong("size") / 1024 / 1024}MB"
                                ))
                            }
                        }
                        UpdateInfo(
                            version = tagName,
                            publishedAt = publishedAt,
                            changelog = body,
                            downloads = downloads
                        )
                    }"""
    uc_src = uc_src.replace(old_parse, new_parse)

    with open(UPDATE_CHECKER_FILE, "w") as f:
        f.write(uc_src)
    print("[7] UpdateChecker: URL changed to GitHub Releases API")
else:
    print("[7] UpdateChecker: already patched or URL not found")

# === 8. Battery & Location tools ===
LOCAL_TOOLS_DIR = "app/src/main/java/me/rerere/rikkahub/data/ai/tools/local"

# Copy tool files
import shutil
for tool_file in ["BatteryTool.kt", "LocationTool.kt"]:
    src = f"proactive/{tool_file}"
    dst = f"{LOCAL_TOOLS_DIR}/{tool_file}"
    if os.path.exists(src):
        shutil.copy2(src, dst)

# Add to LocalToolOption.kt
OPTION_FILE = f"{LOCAL_TOOLS_DIR}/LocalToolOption.kt"
with open(OPTION_FILE, "r") as f:
    opt_src = f.read()

if "BatteryInfo" not in opt_src:
    new_options = '''
    @Serializable
    @SerialName("battery_info")
    data object BatteryInfo : LocalToolOption()

    @Serializable
    @SerialName("location")
    data object Location : LocalToolOption()
'''
    # Insert before the closing brace
    opt_src = opt_src.rstrip().rstrip("}")
    opt_src += new_options + "}\n"
    with open(OPTION_FILE, "w") as f:
        f.write(opt_src)
    print("[8a] LocalToolOption: added BatteryInfo + Location")

# Add to LocalTools.kt
LOCAL_TOOLS_FILE = f"{LOCAL_TOOLS_DIR}/LocalTools.kt"
with open(LOCAL_TOOLS_FILE, "r") as f:
    lt_src = f.read()

if "batteryTool" not in lt_src:
    # Add lazy val declarations
    lt_src = lt_src.replace(
        "val calendarCreateTool by lazy { buildCalendarCreateTool(context) }",
        """val calendarCreateTool by lazy { buildCalendarCreateTool(context) }

    val batteryTool by lazy { buildBatteryTool(context) }

    val locationTool by lazy { buildLocationTool(context) }"""
    )
    # Add to getTools function
    lt_src = lt_src.replace(
        "if (options.contains(LocalToolOption.ScreenTime)) {",
        """if (options.contains(LocalToolOption.BatteryInfo)) {
            tools.add(batteryTool)
        }
        if (options.contains(LocalToolOption.Location)) {
            tools.add(locationTool)
        }
        if (options.contains(LocalToolOption.ScreenTime)) {"""
    )
    with open(LOCAL_TOOLS_FILE, "w") as f:
        f.write(lt_src)
    print("[8b] LocalTools: added battery + location tools")

# Add location permission to manifest
with open(MANIFEST_FILE, "r") as f:
    manifest = f.read()

if "ACCESS_FINE_LOCATION" not in manifest:
    manifest = manifest.replace(
        '<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />',
        '<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />\n    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />\n    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />'
    )
    with open(MANIFEST_FILE, "w") as f:
        f.write(manifest)
    print("[8c] Manifest: added location permissions")

print("[8] Battery & Location tools: done")

# === 9. Register ProactiveSettingsActivity in Manifest ===
with open(MANIFEST_FILE, "r") as f:
    manifest = f.read()

activity_tag = '''        <activity
            android:name=".data.service.ProactiveSettingsActivity"
            android:exported="true"
            android:label="主动消息设置">
            <intent-filter>
                <action android:name="me.rerere.rikkahub.PROACTIVE_SETTINGS" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>'''

if "ProactiveSettingsActivity" not in manifest:
    manifest = manifest.replace("</application>", activity_tag + "\n    </application>")
    with open(MANIFEST_FILE, "w") as f:
        f.write(manifest)
    print("[9] Manifest: registered ProactiveSettingsActivity")
else:
    print("[9] ProactiveSettingsActivity: already registered")

# === 10. Add Proactive Settings entry in SettingPage ===
SETTING_PAGE = "app/src/main/java/me/rerere/rikkahub/ui/pages/setting/SettingPage.kt"
with open(SETTING_PAGE, "r") as f:
    sp = f.read()

proactive_entry = '''                    item(
                        onClick = {
                            val intent = android.content.Intent(context, me.rerere.rikkahub.data.service.ProactiveSettingsActivity::class.java)
                            context.startActivity(intent)
                        },
                        leadingContent = { Icon(HugeIcons.Megaphone01, null) },
                        supportingContent = { Text("配置主动消息的API和间隔") },
                        headlineContent = { Text("主动消息") },
                    )'''

# Insert after the SettingWeb item block
marker = '''                    item(
                        onClick = { navController.navigate(Screen.SettingWeb) },
                        leadingContent = { Icon(HugeIcons.ServerStack01, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_web_server_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_web_server)) },
                    )'''

if "主动消息" not in sp:
    if marker in sp:
        sp = sp.replace(marker, marker + "\n" + proactive_entry)
        # Also need to add context = LocalContext.current if not already there
        if "val context = LocalContext.current" not in sp:
            # Add it after navController declaration
            sp = sp.replace(
                "val navController = LocalNavController.current",
                "val navController = LocalNavController.current\n    val context = LocalContext.current"
            )
        with open(SETTING_PAGE, "w") as f:
            f.write(sp)
        print("[10] SettingPage: added proactive settings entry")
    else:
        print("[10] WARNING: marker not found in SettingPage.kt")
else:
    print("[10] Proactive settings entry: already exists")

# === 11. Copy ProactiveMessageWorker.kt to target ===
# (handled in workflow cp command above, just ensure patch.py is aware)
print("[11] ProactiveMessageWorker: handled in workflow cp step")

# === 12. Fix code block readability ===
CODE_BLOCK_FILE = "app/src/main/java/me/rerere/rikkahub/ui/components/richtext/HighlightCodeBlock.kt"
with open(CODE_BLOCK_FILE, "r") as f:
    cb_src = f.read()

# Add Color import if missing
if "import androidx.compose.ui.graphics.Color" not in cb_src:
    last_import = cb_src.rfind("\nimport ")
    next_nl = cb_src.find("\n", last_import + 1)
    cb_src = cb_src[:next_nl + 1] + "import androidx.compose.ui.graphics.Color\n" + cb_src[next_nl + 1:]
    print("[12a] Added Color import to HighlightCodeBlock.kt")

# Replace surfaceContainer background with a fixed dark color for readability
cb_src = cb_src.replace(
    ".background(MaterialTheme.colorScheme.surfaceContainer)",
    ".background(Color(0xFF1E1E2E))"
)
# Replace header background
cb_src = cb_src.replace(
    ".background(MaterialTheme.colorScheme.surfaceContainerHighest)",
    ".background(Color(0xFF2A2A3E))"
)
# Replace border color
cb_src = cb_src.replace(
    ".border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)",
    ".border(1.dp, Color(0xFF3A3A4E), MaterialTheme.shapes.large)"
)
# Replace onSurfaceVariant for language label and line numbers to be lighter
cb_src = cb_src.replace(
    "color = MaterialTheme.colorScheme.onSurfaceVariant\n                .copy(alpha = 0.5f)",
    "color = Color(0xFFABB2BF).copy(alpha = 0.7f)"
)
cb_src = cb_src.replace(
    "color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)",
    "color = Color(0xFFABB2BF).copy(alpha = 0.5f)"
)
cb_src = cb_src.replace(
    "val iconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)",
    "val iconTint = Color(0xFFABB2BF).copy(alpha = 0.7f)"
)

with open(CODE_BLOCK_FILE, "w") as f:
    f.write(cb_src)
print("[12] Code block readability fix: OK")

# === 13. 普通回复成功后：标记最后一条用户消息为已处理 + 取消排队中的主动巡检 ===
CHAT_SERVICE_FILE = "app/src/main/java/me/rerere/rikkahub/service/ChatService.kt"
with open(CHAT_SERVICE_FILE, "r") as f:
    cs = f.read()

if "ProactiveMessageReceiver.cancelNow" not in cs:
    imp_receiver = "import me.rerere.rikkahub.data.service.ProactiveMessageReceiver"
    imp_store = "import me.rerere.rikkahub.data.service.ProactiveStateStore"
    if imp_receiver not in cs:
        anchor = "import me.rerere.rikkahub.data.repository.ConversationRepository"
        if anchor in cs:
            cs = cs.replace(anchor, imp_receiver + "\n" + imp_store + "\n" + anchor, 1)
        else:
            last_import = cs.rfind("\nimport ")
            next_nl = cs.find("\n", last_import + 1)
            cs = cs[:next_nl + 1] + imp_receiver + "\n" + imp_store + "\n" + cs[next_nl + 1:]
    hook_marker = "saveConversation(conversationId, finalConversation)"
    hook_block = hook_marker + "\n" + """            // [proactive] 普通回复已落地：标记最后一条用户消息为已处理，并取消排队中的主动巡检。
            runCatching {
                finalConversation.currentMessages.lastOrNull { it.role == MessageRole.USER }
                    ?.id?.toString()
                    ?.let { ProactiveStateStore(context).markUserMessageHandled(it, System.currentTimeMillis()) }
            }
            ProactiveMessageReceiver.cancelNow(context)"""
    if hook_marker in cs:
        cs = cs.replace(hook_marker, hook_block, 1)
    with open(CHAT_SERVICE_FILE, "w") as f:
        f.write(cs)
    print("[13] ChatService: hooked markUserMessageHandled + cancelNow on reply success")
else:
    print("[13] ChatService: hook already present")
