@file:OptIn(ExperimentalMaterial3Api::class)

package com.freewind.permissionrequestdemo

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val refreshTick = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PermissionDemoApp(
                        refreshTick = refreshTick.asStateFlow(),
                        onRefresh = ::refreshPermissions,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        lifecycleScope.launch {
            refreshTick.emit(System.currentTimeMillis())
        }
    }
}

private enum class PermissionKind(val label: String) {
    Runtime("运行时"),
    Special("特殊"),
}

private data class PermissionItem(
    val title: String,
    val code: String,
    val summary: String,
    val detail: String,
    val caution: String,
    val kind: PermissionKind,
    val minSdk: Int = Build.VERSION_CODES.M,
    val maxSdk: Int? = null,
    val permission: String? = null,
    val requestBatch: String? = null,
    val openIntent: (Context) -> Intent? = { null },
    val statusCheck: (Context) -> PermissionStatus = { PermissionStatus.Unsupported },
)

private enum class PermissionStatus(val label: String) {
    Granted("已开启"),
    Denied("未开启"),
    NeedsManual("手动"),
    Unsupported("不适用"),
}

private val permissionCatalog = listOf(
    runtimePermission(
        title = "相机",
        code = "CAMERA",
        permission = Manifest.permission.CAMERA,
        summary = "拍照、扫码、视频采集",
        detail = "允许应用打开摄像头，适合扫码、拍照、视频录制、AR 等场景。",
        caution = "开启后 app 可直接读取摄像头画面；若仅偶发使用，可按需开启。",
    ),
    runtimePermission(
        title = "通知",
        code = "POST_NOTIFICATIONS",
        permission = Manifest.permission.POST_NOTIFICATIONS,
        minSdk = 33,
        summary = "发送系统通知",
        detail = "Android 13+ 需要显式授权，应用才能弹出通知、前台服务提示等。",
        caution = "关闭后前台服务仍可能显示受限提示；不同 ROM 的通知管理页路径略有差异。",
    ),
    runtimePermission(
        title = "麦克风",
        code = "RECORD_AUDIO",
        permission = Manifest.permission.RECORD_AUDIO,
        summary = "录音、语音通话、语音识别",
        detail = "允许应用录制声音，常见于语音输入、会议、通话、实时识别。",
        caution = "部分 ROM 会联动显示隐私指示器；后台采集通常会被系统重点提示。",
    ),
    runtimePermission(
        title = "精确定位",
        code = "ACCESS_FINE_LOCATION",
        permission = Manifest.permission.ACCESS_FINE_LOCATION,
        requestBatch = "location",
        summary = "GPS 精确位置",
        detail = "允许应用拿到高精度经纬度，用于导航、围栏、到店、打车。",
        caution = "Android 12+ 用户还可选择只给大致位置；精确定位可能仍被降级。",
    ),
    runtimePermission(
        title = "模糊定位",
        code = "ACCESS_COARSE_LOCATION",
        permission = Manifest.permission.ACCESS_COARSE_LOCATION,
        requestBatch = "location",
        summary = "大致位置",
        detail = "允许应用拿到较粗粒度位置，通常靠基站/Wi‑Fi 推断。",
        caution = "有些能力仅需模糊定位；若只做区域判断，优先它更稳妥。",
    ),
    runtimePermission(
        title = "后台定位",
        code = "ACCESS_BACKGROUND_LOCATION",
        permission = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        minSdk = 29,
        summary = "后台持续定位",
        detail = "允许应用在不打开界面时继续访问位置，用于轨迹、围栏、守护类能力。",
        caution = "Android 10+ 往往不能随首轮弹窗直接拿到，通常需先进前台定位，再进设置页补开。",
    ),
    runtimePermission(
        title = "联系人读取",
        code = "READ_CONTACTS",
        permission = Manifest.permission.READ_CONTACTS,
        requestBatch = "contacts",
        summary = "读取通讯录",
        detail = "允许读取联系人姓名、号码、邮箱等，用于选人、同步、去重。",
        caution = "通讯录很敏感；若仅需系统选人，优先不用全量读权限。",
    ),
    runtimePermission(
        title = "联系人写入",
        code = "WRITE_CONTACTS",
        permission = Manifest.permission.WRITE_CONTACTS,
        requestBatch = "contacts",
        summary = "修改通讯录",
        detail = "允许新增、编辑、删除联系人记录。",
        caution = "容易造成用户真实数据变更；建议只在明确编辑场景下开启。",
    ),
    runtimePermission(
        title = "账户读取",
        code = "GET_ACCOUNTS",
        permission = Manifest.permission.GET_ACCOUNTS,
        maxSdk = 22,
        summary = "读取设备账户列表",
        detail = "旧系统上可读取设备账户，用于账户联想与同步。",
        caution = "新系统基本不再给第三方常规使用；主要为历史兼容。",
    ),
    runtimePermission(
        title = "日历读取",
        code = "READ_CALENDAR",
        permission = Manifest.permission.READ_CALENDAR,
        requestBatch = "calendar",
        summary = "读取日程",
        detail = "允许读取系统日历、事件、提醒。",
        caution = "涉及用户行程；很多场景可改为导入 ICS 或手工填写。",
    ),
    runtimePermission(
        title = "日历写入",
        code = "WRITE_CALENDAR",
        permission = Manifest.permission.WRITE_CALENDAR,
        requestBatch = "calendar",
        summary = "写入日程",
        detail = "允许创建和修改系统日历事件与提醒。",
        caution = "错误写入会污染用户日历；适合会议、提醒、机票行程类 app。",
    ),
    runtimePermission(
        title = "图片媒体",
        code = "READ_MEDIA_IMAGES",
        permission = Manifest.permission.READ_MEDIA_IMAGES,
        minSdk = 33,
        requestBatch = "media",
        summary = "读取图片媒体",
        detail = "Android 13+ 分拆出的图片读取权限。",
        caution = "若只需用户挑选个别文件，优先系统 Photo Picker，不必拿全量权限。",
    ),
    runtimePermission(
        title = "视频媒体",
        code = "READ_MEDIA_VIDEO",
        permission = Manifest.permission.READ_MEDIA_VIDEO,
        minSdk = 33,
        requestBatch = "media",
        summary = "读取视频媒体",
        detail = "Android 13+ 分拆出的视频读取权限。",
        caution = "视频文件较大；授权后 app 可枚举本地视频列表。",
    ),
    runtimePermission(
        title = "音频媒体",
        code = "READ_MEDIA_AUDIO",
        permission = Manifest.permission.READ_MEDIA_AUDIO,
        minSdk = 33,
        requestBatch = "media",
        summary = "读取音频媒体",
        detail = "Android 13+ 分拆出的音频读取权限。",
        caution = "常用于本地播放器、播客、录音管理。",
    ),
    runtimePermission(
        title = "用户选定照片",
        code = "READ_MEDIA_VISUAL_USER_SELECTED",
        permission = Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        minSdk = 34,
        summary = "读取用户手选照片/视频",
        detail = "Android 14+ 的受限媒体访问能力，只允许读用户明确挑选的内容。",
        caution = "比全量媒体更克制；但仅覆盖用户选择过的文件。",
    ),
    runtimePermission(
        title = "外部存储读取",
        code = "READ_EXTERNAL_STORAGE",
        permission = Manifest.permission.READ_EXTERNAL_STORAGE,
        maxSdk = 32,
        summary = "读取外部存储",
        detail = "Android 12 及以下常见的历史存储读取权限。",
        caution = "Android 13+ 被媒体分拆权限替代。",
    ),
    runtimePermission(
        title = "外部存储写入",
        code = "WRITE_EXTERNAL_STORAGE",
        permission = Manifest.permission.WRITE_EXTERNAL_STORAGE,
        maxSdk = 29,
        summary = "写入外部存储",
        detail = "Android 10 及以下常见写存储权限。",
        caution = "分区存储后已逐步退出主流方案；多用 MediaStore / SAF。",
    ),
    runtimePermission(
        title = "蓝牙扫描",
        code = "BLUETOOTH_SCAN",
        permission = Manifest.permission.BLUETOOTH_SCAN,
        minSdk = 31,
        requestBatch = "bluetooth",
        summary = "扫描附近蓝牙设备",
        detail = "Android 12+ 拆出的蓝牙扫描权限，BLE 搜索常用。",
        caution = "一些设备扫描仍可能伴随定位开关要求。",
    ),
    runtimePermission(
        title = "蓝牙连接",
        code = "BLUETOOTH_CONNECT",
        permission = Manifest.permission.BLUETOOTH_CONNECT,
        minSdk = 31,
        requestBatch = "bluetooth",
        summary = "连接已知蓝牙设备",
        detail = "Android 12+ 连接、读取设备名称、状态常需它。",
        caution = "不授权时即便已配对，也可能无法连或拿不到设备信息。",
    ),
    runtimePermission(
        title = "蓝牙广播",
        code = "BLUETOOTH_ADVERTISE",
        permission = Manifest.permission.BLUETOOTH_ADVERTISE,
        minSdk = 31,
        requestBatch = "bluetooth",
        summary = "把设备当蓝牙外设广播",
        detail = "允许设备发 BLE 广播，常用于配网、近场发现。",
        caution = "部分机型/ROM 对后台广播限制更严。",
    ),
    runtimePermission(
        title = "附近 Wi‑Fi 设备",
        code = "NEARBY_WIFI_DEVICES",
        permission = Manifest.permission.NEARBY_WIFI_DEVICES,
        minSdk = 33,
        summary = "扫描附近 Wi‑Fi 设备",
        detail = "Android 13+ 近距离 Wi‑Fi 相关能力权限，如 P2P/配网。",
        caution = "不等同于联网权限；更偏发现与近场交互。",
    ),
    runtimePermission(
        title = "电话状态",
        code = "READ_PHONE_STATE",
        permission = Manifest.permission.READ_PHONE_STATE,
        requestBatch = "phone",
        summary = "读取电话/设备状态",
        detail = "允许读取部分电话状态、SIM、通话相关状态。",
        caution = "不同 Android 版本暴露字段差异很大。",
    ),
    runtimePermission(
        title = "电话号码",
        code = "READ_PHONE_NUMBERS",
        permission = Manifest.permission.READ_PHONE_NUMBERS,
        minSdk = 26,
        requestBatch = "phone",
        summary = "读取本机号码",
        detail = "允许读取与本机号码相关信息。",
        caution = "很多设备/SIM 并不会真实返回号码。",
    ),
    runtimePermission(
        title = "拨打电话",
        code = "CALL_PHONE",
        permission = Manifest.permission.CALL_PHONE,
        requestBatch = "phone",
        summary = "直接发起拨号",
        detail = "允许跳过拨号盘确认，直接打电话。",
        caution = "风险高；误触会直接外呼。",
    ),
    runtimePermission(
        title = "接听来电",
        code = "ANSWER_PHONE_CALLS",
        permission = Manifest.permission.ANSWER_PHONE_CALLS,
        minSdk = 26,
        requestBatch = "phone",
        summary = "接听来电",
        detail = "允许应用接听正在响铃的电话。",
        caution = "通常只对电话类 app 有意义。",
    ),
    runtimePermission(
        title = "读取通话记录",
        code = "READ_CALL_LOG",
        permission = Manifest.permission.READ_CALL_LOG,
        requestBatch = "phone",
        summary = "读取通话记录",
        detail = "允许访问系统通话记录列表。",
        caution = "高度敏感；Play 审核也较严。",
    ),
    runtimePermission(
        title = "写入通话记录",
        code = "WRITE_CALL_LOG",
        permission = Manifest.permission.WRITE_CALL_LOG,
        requestBatch = "phone",
        summary = "修改通话记录",
        detail = "允许新增、修改、删除通话记录。",
        caution = "常要求更高场景正当性；不少场景仅默认拨号器可稳定使用。",
    ),
    runtimePermission(
        title = "语音邮箱",
        code = "ADD_VOICEMAIL",
        permission = Manifest.permission.ADD_VOICEMAIL,
        requestBatch = "phone",
        summary = "添加语音邮箱记录",
        detail = "允许在系统里写语音邮箱相关记录。",
        caution = "普通 app 很少用到；设备支持度有限。",
    ),
    runtimePermission(
        title = "发送短信",
        code = "SEND_SMS",
        permission = Manifest.permission.SEND_SMS,
        requestBatch = "sms",
        summary = "直接发短信",
        detail = "允许应用直接发送短信。",
        caution = "费用与误发风险高；审核非常敏感。",
    ),
    runtimePermission(
        title = "接收短信",
        code = "RECEIVE_SMS",
        permission = Manifest.permission.RECEIVE_SMS,
        requestBatch = "sms",
        summary = "接收短信",
        detail = "允许接收普通短信广播。",
        caution = "Android 对短信类权限监管很严；验证码场景优先 SMS Retriever。",
    ),
    runtimePermission(
        title = "读取短信",
        code = "READ_SMS",
        permission = Manifest.permission.READ_SMS,
        requestBatch = "sms",
        summary = "读取短信内容",
        detail = "允许访问短信数据库。",
        caution = "极敏感；多数 app 没必要拿。",
    ),
    runtimePermission(
        title = "接收 WAP Push",
        code = "RECEIVE_WAP_PUSH",
        permission = Manifest.permission.RECEIVE_WAP_PUSH,
        requestBatch = "sms",
        summary = "接收运营商推送短信",
        detail = "允许接收 WAP Push/配置类消息。",
        caution = "普通 app 极少需要。",
    ),
    runtimePermission(
        title = "接收彩信",
        code = "RECEIVE_MMS",
        permission = Manifest.permission.RECEIVE_MMS,
        requestBatch = "sms",
        summary = "接收彩信",
        detail = "允许接收 MMS。",
        caution = "同样高度垂直，普通 app 通常不需要。",
    ),
    runtimePermission(
        title = "身体传感器",
        code = "BODY_SENSORS",
        permission = Manifest.permission.BODY_SENSORS,
        requestBatch = "health",
        summary = "读取心率等传感器",
        detail = "读取心率、血氧等身体传感器数据。",
        caution = "健康数据敏感；部分设备无此硬件。",
    ),
    runtimePermission(
        title = "后台身体传感器",
        code = "BODY_SENSORS_BACKGROUND",
        permission = Manifest.permission.BODY_SENSORS_BACKGROUND,
        minSdk = 33,
        requestBatch = "health",
        summary = "后台读取身体传感器",
        detail = "允许 app 不在前台时继续读身体传感器。",
        caution = "和后台定位类似，很多 ROM 会更保守。",
    ),
    runtimePermission(
        title = "身体活动识别",
        code = "ACTIVITY_RECOGNITION",
        permission = Manifest.permission.ACTIVITY_RECOGNITION,
        minSdk = 29,
        summary = "识别走路/跑步/骑行",
        detail = "允许识别用户运动状态，用于计步、运动记录、出行判断。",
        caution = "通常依赖 Google Play 服务或厂商能力。",
    ),
    runtimePermission(
        title = "UWB 测距",
        code = "UWB_RANGING",
        permission = Manifest.permission.UWB_RANGING,
        minSdk = 31,
        summary = "超宽带近距测距",
        detail = "允许使用 UWB 进行厘米级近距离测距。",
        caution = "仅少数硬件支持。",
    ),
    specialPermission(
        title = "悬浮窗",
        code = "SYSTEM_ALERT_WINDOW",
        summary = "在其他 app 上层显示",
        detail = "允许应用在其他应用上方显示浮层，常见于悬浮球、全局工具条。",
        caution = "风险较高，很多 ROM 会单独管控；系统不会给标准 runtime 弹窗。",
        minSdk = 23,
        openIntent = { context ->
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
        },
        statusCheck = { context ->
            if (Build.VERSION.SDK_INT < 23) PermissionStatus.Unsupported
            else if (Settings.canDrawOverlays(context)) PermissionStatus.Granted
            else PermissionStatus.NeedsManual
        },
    ),
    specialPermission(
        title = "修改系统设置",
        code = "WRITE_SETTINGS",
        summary = "改亮度、铃声、系统参数",
        detail = "允许应用修改部分系统设置，如亮度、铃声、自动旋转等。",
        caution = "系统不会给普通弹窗，需要进入专门设置页开启。",
        minSdk = 23,
        openIntent = { context ->
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        },
        statusCheck = { context ->
            if (Build.VERSION.SDK_INT < 23) PermissionStatus.Unsupported
            else if (Settings.System.canWrite(context)) PermissionStatus.Granted
            else PermissionStatus.NeedsManual
        },
    ),
    specialPermission(
        title = "全部文件访问",
        code = "MANAGE_EXTERNAL_STORAGE",
        summary = "读写全部共享文件",
        detail = "Android 11+ 的 All files access，适合文件管理器、备份工具。",
        caution = "极敏感；商店审核严格。多数场景应优先 SAF/MediaStore。",
        minSdk = 30,
        openIntent = { context ->
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
        },
        statusCheck = {
            if (Build.VERSION.SDK_INT < 30) PermissionStatus.Unsupported
            else if (Environment.isExternalStorageManager()) PermissionStatus.Granted
            else PermissionStatus.NeedsManual
        },
    ),
    specialPermission(
        title = "精确闹钟",
        code = "SCHEDULE_EXACT_ALARM",
        summary = "准点闹钟/定时器",
        detail = "允许应用精确触发闹钟，适合日历、闹钟、提醒器、计时器。",
        caution = "Android 12+ 对精确闹钟额外收紧；有些机型需用户手动打开。",
        minSdk = 31,
        openIntent = { context ->
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        },
        statusCheck = { context ->
            if (Build.VERSION.SDK_INT < 31) PermissionStatus.Unsupported
            else {
                val alarmManager = context.getSystemService(AlarmManager::class.java)
                if (alarmManager?.canScheduleExactAlarms() == true) PermissionStatus.Granted
                else PermissionStatus.NeedsManual
            }
        },
    ),
    specialPermission(
        title = "忽略电池优化",
        code = "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
        summary = "减少系统省电限制",
        detail = "允许应用请求系统别过度省电限制它，常用于守护、持续同步、设备连接。",
        caution = "系统通常会强提示；滥用会耗电明显。",
        minSdk = 23,
        openIntent = { context ->
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            )
        },
        statusCheck = { context ->
            if (Build.VERSION.SDK_INT < 23) PermissionStatus.Unsupported
            else {
                val powerManager = context.getSystemService(PowerManager::class.java)
                if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true) {
                    PermissionStatus.Granted
                } else {
                    PermissionStatus.NeedsManual
                }
            }
        },
    ),
    specialPermission(
        title = "安装未知应用",
        code = "REQUEST_INSTALL_PACKAGES",
        summary = "允许本 app 安装 APK",
        detail = "允许应用作为来源安装 APK，常见于企业分发、升级器。",
        caution = "Android 8+ 按来源分别授权；有明显安全风险。",
        minSdk = 26,
        openIntent = { context ->
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        },
        statusCheck = { context ->
            if (Build.VERSION.SDK_INT < 26) PermissionStatus.Unsupported
            else if (context.packageManager.canRequestPackageInstalls()) PermissionStatus.Granted
            else PermissionStatus.NeedsManual
        },
    ),
    specialPermission(
        title = "使用情况访问",
        code = "PACKAGE_USAGE_STATS",
        summary = "读取 app 使用时长/前台情况",
        detail = "允许读取应用使用统计，常见于屏幕时间、启动器、自动化工具。",
        caution = "走 AppOps，不是普通 runtime 权限；需跳到专门使用情况访问页。",
        minSdk = 21,
        openIntent = {
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        },
        statusCheck = { context ->
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            }
            if (mode == AppOpsManager.MODE_ALLOWED) PermissionStatus.Granted else PermissionStatus.NeedsManual
        },
    ),
)

private fun runtimePermission(
    title: String,
    code: String,
    permission: String,
    summary: String,
    detail: String,
    caution: String,
    minSdk: Int = 23,
    maxSdk: Int? = null,
    requestBatch: String? = null,
) = PermissionItem(
    title = title,
    code = code,
    summary = summary,
    detail = detail,
    caution = caution,
    kind = PermissionKind.Runtime,
    minSdk = minSdk,
    maxSdk = maxSdk,
    permission = permission,
    requestBatch = requestBatch,
    statusCheck = { context ->
        when {
            !isSupported(minSdk, maxSdk) -> PermissionStatus.Unsupported
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ->
                PermissionStatus.Granted
            else -> PermissionStatus.Denied
        }
    },
)

private fun specialPermission(
    title: String,
    code: String,
    summary: String,
    detail: String,
    caution: String,
    minSdk: Int,
    openIntent: (Context) -> Intent?,
    statusCheck: (Context) -> PermissionStatus,
) = PermissionItem(
    title = title,
    code = code,
    summary = summary,
    detail = detail,
    caution = caution,
    kind = PermissionKind.Special,
    minSdk = minSdk,
    openIntent = openIntent,
    statusCheck = statusCheck,
)

private fun isSupported(minSdk: Int, maxSdk: Int?) =
    Build.VERSION.SDK_INT >= minSdk && (maxSdk == null || Build.VERSION.SDK_INT <= maxSdk)

@Composable
private fun PermissionDemoApp(
    refreshTick: kotlinx.coroutines.flow.StateFlow<Long>,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val tick by refreshTick.collectAsStateWithLifecycle()
    var selectedPermission by remember { mutableStateOf<PermissionItem?>(null) }
    var autoRequested by rememberSaveable { mutableStateOf(false) }

    val visibleItems = remember {
        permissionCatalog.filter { isSupported(it.minSdk, it.maxSdk) }
    }

    val permissionStatuses by produceState(
        initialValue = emptyMap<String, PermissionStatus>(),
        key1 = context,
        key2 = tick,
    ) {
        value = visibleItems.associate { item ->
            item.code to item.statusCheck(context)
        }
    }

    val runtimeItems = remember(visibleItems) {
        visibleItems.filter { it.kind == PermissionKind.Runtime }
    }

    val autoRequestPermissions by remember(runtimeItems, permissionStatuses) {
        mutableStateOf(
            runtimeItems
                .filter { permissionStatuses[it.code] == PermissionStatus.Denied }
                .mapNotNull { item ->
                    val permission = item.permission
                    if (permission == Manifest.permission.ACCESS_BACKGROUND_LOCATION) {
                        null
                    } else {
                        permission
                    }
                }
                .distinct(),
        )
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        autoRequested = true
        onRefresh()
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        onRefresh()
    }

    LaunchedEffect(autoRequestPermissions, autoRequested) {
        if (!autoRequested && autoRequestPermissions.isNotEmpty()) {
            runtimeLauncher.launch(autoRequestPermissions.toTypedArray())
        }
        if (autoRequestPermissions.isEmpty()) {
            autoRequested = true
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("权限总览与申请") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "refresh")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OverviewCard(permissionStatuses = permissionStatuses)
            }

            items(visibleItems, key = { it.code }) { item ->
                PermissionCard(
                    item = item,
                    status = permissionStatuses[item.code] ?: PermissionStatus.Unsupported,
                    onInfo = { selectedPermission = item },
                    onRequest = {
                        when (item.kind) {
                            PermissionKind.Runtime -> {
                                item.permission?.let { permission ->
                                    runtimeLauncher.launch(arrayOf(permission))
                                }
                            }

                            PermissionKind.Special -> {
                                openIntentSafely(
                                    context = context,
                                    intent = item.openIntent(context)
                                        ?: appDetailIntent(context),
                                    launch = { settingsLauncher.launch(it) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    selectedPermission?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedPermission = null },
            confirmButton = {
                Button(onClick = { selectedPermission = null }) {
                    Text("知道了")
                }
            },
            title = { Text("${item.title} · ${item.code}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.detail)
                    Text(
                        text = "注意：${item.caution}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
        )
    }
}

@Composable
private fun OverviewCard(permissionStatuses: Map<String, PermissionStatus>) {
    val granted = permissionStatuses.values.count { it == PermissionStatus.Granted }
    val denied = permissionStatuses.values.count { it == PermissionStatus.Denied }
    val manual = permissionStatuses.values.count { it == PermissionStatus.NeedsManual }
    val unsupported = permissionStatuses.values.count { it == PermissionStatus.Unsupported }

    ElevatedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("目标：尽量自动申请；系统不允许自动弹窗的，直达对应设置页。", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip("已开启 $granted")
                StatusChip("待弹窗 $denied")
                StatusChip("手动 $manual")
                StatusChip("不适用 $unsupported")
                StatusChip("API ${Build.VERSION.SDK_INT}")
            }
            Text(
                "说明：这里覆盖第三方 app 常见可声明/可申请权限。系统签名级权限、OEM 私有权限不在内。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusChip(text: String) {
    AssistChip(onClick = {}, label = { Text(text) })
}

@Composable
private fun PermissionCard(
    item: PermissionItem,
    status: PermissionStatus,
    onInfo: () -> Unit,
    onRequest: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when (status) {
                PermissionStatus.Granted -> MaterialTheme.colorScheme.primaryContainer
                PermissionStatus.Denied -> MaterialTheme.colorScheme.errorContainer
                PermissionStatus.NeedsManual -> MaterialTheme.colorScheme.tertiaryContainer
                PermissionStatus.Unsupported -> MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${item.kind.label} · ${item.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onInfo) {
                    Icon(Icons.Default.Info, contentDescription = "info")
                }
            }

            Text(
                item.summary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                item.permission ?: "settings:${item.code}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(status.label)
                if (item.minSdk > 1) {
                    StatusChip("minSdk ${item.minSdk}")
                }
                item.maxSdk?.let { StatusChip("maxSdk $it") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (status) {
                    PermissionStatus.Granted -> {
                        FilledTonalButton(onClick = onInfo) {
                            Text("查看说明")
                        }
                    }

                    PermissionStatus.Denied -> {
                        Button(onClick = onRequest) {
                            Text("立即申请")
                        }
                        OutlinedButton(onClick = onInfo) {
                            Text("Info")
                        }
                    }

                    PermissionStatus.NeedsManual -> {
                        Button(onClick = onRequest) {
                            Text("去开启")
                        }
                        OutlinedButton(onClick = onInfo) {
                            Text("Info")
                        }
                    }

                    PermissionStatus.Unsupported -> {
                        FilledTonalButton(onClick = onInfo) {
                            Text("查看原因")
                        }
                    }
                }
            }
        }
    }
}

private fun openIntentSafely(
    context: Context,
    intent: Intent,
    launch: (Intent) -> Unit,
) {
    try {
        launch(intent)
    } catch (_: ActivityNotFoundException) {
        launch(appDetailIntent(context))
    }
}

private fun appDetailIntent(context: Context) =
    Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
