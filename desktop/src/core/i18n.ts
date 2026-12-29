import { DIRECT_WEATHER } from '../weather/host';
/**
 * Interface language handling.
 *
 * Replaces the Android resource-configuration approach
 * (com.clockmods.LocaleManager + res/values-*): message tables generated from the
 * original string resources are selected at call time, and changing the language
 * re-renders the UI instead of recreating an Activity.
 *
 * Placeholders keep the Android `%1$s` / `%1$d` / `%%` syntax so the generated
 * table can be compared against the original XML.
 */
import { ARRAYS, MESSAGES } from './messages.generated';
import type { ArrayKey, MessageKey } from './messages.generated';
import { LANGUAGE_ENGLISH, LANGUAGE_SIMPLIFIED, LANGUAGE_TRADITIONAL, prefs } from './prefs';
import type { Lang } from '../format/date-formatter';
import { pangu } from '../format/text-spacing';

export type { ArrayKey, MessageKey };

/** Web-only copy, plus overrides where the Android wording named Android APIs. */
const WEB_MESSAGES: Record<string, Record<string, string>> = {
  'zh-Hans': {
    alarm_add: "添加闹钟",
    alarm_alternating: "大小周",
    alarm_anchor_week: "起始周（选择该周任意日期）",
    alarm_big_days: "大周工作日（默认单休）",
    alarm_choose_days: "请至少选择一天",
    alarm_clear_dates: "清空已选日期",
    alarm_cycle_day: "第 %1$d 天",
    alarm_cycle_length: "轮班周期",
    alarm_cycle_start: "轮班开始日",
    alarm_date_count: "已选 %1$d 个日期",
    alarm_days: "%1$d 天",
    alarm_default_ringtone: "默认铃声",
    alarm_delete: "删除闹钟",
    alarm_delete_confirm: "删除这个闹钟及其预定提醒？",
    alarm_edit_title: "编辑闹钟",
    alarm_empty: "尚无闹钟，点右下角按钮添加",
    alarm_excluded_dates: "暂时禁用日期",
    alarm_extra_dates: "预定启用日期",
    alarm_holiday_coverage: "法定节假日和调休工作日使用已发布的 2025–2027 年安排；未发布年份不会推测排班。",
    alarm_holidays: "中国大陆法定节假日",
    alarm_label: "闹钟名称",
    alarm_next_month: "下个月",
    alarm_no_next: "没有可用的未来响铃日期，请检查重复规则或已选日期",
    alarm_once: "单次",
    alarm_once_date: "响铃日期",
    alarm_previous_month: "上个月",
    alarm_random_buttons: "随机交换提醒按钮",
    alarm_repeat: "重复",
    alarm_rest_day: "休息，不响铃",
    alarm_rest_mode: "休息日闹钟",
    alarm_ringtone: "铃声",
    alarm_ringtone_unavailable: "此设备没有可用的系统铃声选择器",
    alarm_settings: "闹钟与到时提醒",
    alarm_volume_snooze: "音量键稍后提醒",
    timing_keep_screen_on: "计时期间保持屏幕常亮",
    countdown_dismiss: "结束倒计时",
    pomodoro_dismiss: "停止计时",
    alarm_volume_min: "起始音量",
    alarm_volume_max: "结束音量",
    alarm_shift: "轮班制",
    alarm_silent: "静音",
    alarm_small_days: "小周工作日（默认双休）",
    alarm_snooze: "稍后提醒",
    alarm_start_big: "以大周开始",
    alarm_swipe_controls: "滑动操作闹钟",
    alarm_swipe_snoozed: "%1$d分钟后再次响铃",
    alarm_swipe_stopped: "闹钟已停止",
    alarm_swipe_hint: "将闹钟拖向所选操作后松手",
    alarm_tray_note: "在托盘中仍可提醒，恢复运行后会补发到期提醒。",
    alarm_vibrate: "振动",
    alarm_volume_ramp: "铃声渐强",
    alarm_volume_ramp_range: "音量范围 %1$d%% – %2$d%%",
    alarm_weekdays: "自定义星期",
    alarm_workdays: "中国大陆法定工作日",
    countdown_backspace: "退格",
    countdown_delete: "删除倒计时",
    countdown_label: "倒计时标签",
    countdown_minute: "+1 分钟",
    countdown_new: "新建倒计时",
    countdown_untitled: "倒计时 %1$d",
    pomodoro_add_step: "添加阶段",
    pomodoro_drag: "拖动排序",
    pomodoro_duration: "阶段时长",
    pomodoro_edit_sequence: "编辑循环序列",
    pomodoro_next: "下一阶段",
    pomodoro_remove_step: "删除阶段",
    stopwatch_split: "分段",
    stopwatch_total: "总计",
    alarm_set_in: '闹钟将在 %1$s 后响起。',
    alarm_within_minute: '闹钟将在 1 分钟内响起。',
    alarm_duration_day: '%1$d 天',
    alarm_duration_hour: '%1$d 小时',
    alarm_duration_minute: '%1$d 分钟',
    fullscreen_enter: '进入全屏',
    fullscreen_exit: '退出全屏',
    fullscreen_unavailable: '无法切换全屏，请检查宿主或浏览器权限',
    schedule_title: "日程",
    schedule_add: "添加日程",
    schedule_edit: "编辑日程",
    schedule_empty: "暂无日程",
    schedule_all_day: "全天",
    schedule_name: "日程标题",
    schedule_time: "时间",
    schedule_choose_time: "选择时间",
    schedule_save: "保存",
    schedule_delete: "删除",
    schedule_limit: "每天最多添加 %1$d 条日程",
    schedule_save_error: "保存失败，请检查浏览器存储空间后重试",
    schedule_name_required: "请输入日程标题",
    // The browser cannot speak NTP (no UDP), so the wording and mechanism differ.
    use_network_time: '使用网络时间',
    use_network_time_desc: '按 HTTP 响应的 Date 头校准，精度约 1 秒；未获取到有效响应时使用设备时间',
    time_source_url: '校时地址',
    time_source_url_hint: '留空则使用天气代理或当前站点',
    ok: '确定',
    close: '关闭',
    ...(DIRECT_WEATHER ? {
      weather_credentials_group: '天气服务凭据',
      weather_credentials_desc: '凭据仅保存在本机浏览器，不会上传到任何第三方',
      weather_api_host: '专属 API Host（仅域名）',
      weather_credential_id: '凭据 ID（kid）',
      weather_developer_id: '开发者 ID（iss）',
      weather_project_id: '项目 ID（sub）',
      weather_private_key: 'Ed25519 私钥（PKCS#8 Base64）',
      weather_proxy: '代理地址（可选）',
      weather_proxy_desc: '填写后改由代理签名请求，浏览器不再接触私钥，也能绕开跨域限制',
      weather_cors_hint: '若浏览器报跨域错误，请部署 proxy/cloudflare-worker.js 并填入代理地址',
    } : {}),
    alarm_background_note: '网页闹钟需保持本页打开；页面关闭后浏览器不会唤醒它',
    alarm_notification_blocked: '通知权限未授予，到点仅显示全屏提醒',
    update_available: '有新版本可用',
    update_reload: '立即更新',
    settings_applied: '设置已应用',
    install_hint: '可在浏览器菜单中「添加到主屏幕」以全屏运行',
    calendar_jump_year: '年',
    calendar_jump_month: '月',
    orientation_lock_unsupported: '当前浏览器不支持锁定方向，继续跟随窗口尺寸',
    stopwatch_no_laps: '暂无计次',
  },
  'zh-Hant': {
    alarm_add: "新增鬧鐘",
    alarm_alternating: "大小週",
    alarm_anchor_week: "起始週（選擇該週任意日期）",
    alarm_big_days: "大週工作日（預設單休）",
    alarm_choose_days: "請至少選擇一天",
    alarm_clear_dates: "清空已選日期",
    alarm_cycle_day: "第 %1$d 天",
    alarm_cycle_length: "輪班週期",
    alarm_cycle_start: "輪班開始日",
    alarm_date_count: "已選 %1$d 個日期",
    alarm_days: "%1$d 天",
    alarm_default_ringtone: "預設鈴聲",
    alarm_delete: "刪除鬧鐘",
    alarm_delete_confirm: "刪除這個鬧鐘及其預定提醒？",
    alarm_edit_title: "編輯鬧鐘",
    alarm_empty: "尚無鬧鐘，點右下角按鈕新增",
    alarm_excluded_dates: "暫時停用日期",
    alarm_extra_dates: "預定啟用日期",
    alarm_holiday_coverage: "法定節假日和調休工作日使用已發布的 2025–2027 年安排；未發布年份不會推測排班。",
    alarm_holidays: "中國大陸法定節假日",
    alarm_label: "鬧鐘名稱",
    alarm_next_month: "下個月",
    alarm_no_next: "沒有可用的未來響鈴日期，請檢查重複規則或已選日期",
    alarm_once: "單次",
    alarm_once_date: "響鈴日期",
    alarm_previous_month: "上個月",
    alarm_random_buttons: "隨機交換提醒按鈕",
    alarm_repeat: "重複",
    alarm_rest_day: "休息，不響鈴",
    alarm_rest_mode: "休息日鬧鐘",
    alarm_ringtone: "鈴聲",
    alarm_ringtone_unavailable: "此裝置沒有可用的系統鈴聲選擇器",
    alarm_settings: "鬧鐘與到時提醒",
    alarm_volume_snooze: "音量鍵稍後提醒",
    timing_keep_screen_on: "計時期間保持螢幕常亮",
    countdown_dismiss: "結束倒數計時",
    pomodoro_dismiss: "停止計時",
    alarm_volume_min: "起始音量",
    alarm_volume_max: "結束音量",
    alarm_shift: "輪班制",
    alarm_silent: "靜音",
    alarm_small_days: "小週工作日（預設雙休）",
    alarm_snooze: "稍後提醒",
    alarm_start_big: "以大週開始",
    alarm_swipe_controls: "滑動操作鬧鐘",
    alarm_swipe_snoozed: "%1$d分鐘後再次響鈴",
    alarm_swipe_stopped: "鬧鐘已停止",
    alarm_swipe_hint: "將鬧鐘拖向所選操作後放開",
    alarm_tray_note: "在系統匣中仍可提醒，恢復執行後會補發到期提醒。",
    alarm_vibrate: "震動",
    alarm_volume_ramp: "鈴聲漸強",
    alarm_volume_ramp_range: "音量範圍 %1$d%% – %2$d%%",
    alarm_weekdays: "自訂星期",
    alarm_workdays: "中國大陸法定工作日",
    countdown_backspace: "退格",
    countdown_delete: "刪除倒數計時",
    countdown_label: "倒數計時標籤",
    countdown_minute: "+1 分鐘",
    countdown_new: "新增倒數計時",
    countdown_untitled: "倒數計時 %1$d",
    pomodoro_add_step: "新增階段",
    pomodoro_drag: "拖曳排序",
    pomodoro_duration: "階段時長",
    pomodoro_edit_sequence: "編輯循環順序",
    pomodoro_next: "下一階段",
    pomodoro_remove_step: "刪除階段",
    stopwatch_split: "分段",
    stopwatch_total: "總計",
    alarm_set_in: '鬧鐘將在 %1$s 後響起。',
    alarm_within_minute: '鬧鐘將在 1 分鐘內響起。',
    alarm_duration_day: '%1$d 天',
    alarm_duration_hour: '%1$d 小時',
    alarm_duration_minute: '%1$d 分鐘',
    fullscreen_enter: '進入全螢幕',
    fullscreen_exit: '退出全螢幕',
    fullscreen_unavailable: '無法切換全螢幕，請檢查宿主或瀏覽器權限',
    schedule_title: "日程",
    schedule_add: "新增日程",
    schedule_edit: "編輯日程",
    schedule_empty: "暫無日程",
    schedule_all_day: "全天",
    schedule_name: "日程標題",
    schedule_time: "時間",
    schedule_choose_time: "選擇時間",
    schedule_save: "儲存",
    schedule_delete: "刪除",
    schedule_limit: "每天最多新增 %1$d 條日程",
    schedule_save_error: "儲存失敗，請檢查瀏覽器儲存空間後重試",
    schedule_name_required: "請輸入日程標題",
    use_network_time: '使用網路時間',
    use_network_time_desc: '依 HTTP 回應的 Date 標頭校準，精度約 1 秒；未取得有效回應時使用裝置時間',
    time_source_url: '校時位址',
    time_source_url_hint: '留空則使用天氣代理或目前站點',
    ok: '確定',
    close: '關閉',
    ...(DIRECT_WEATHER ? {
      weather_credentials_group: '天氣服務憑證',
      weather_credentials_desc: '憑證僅儲存在本機瀏覽器，不會上傳到任何第三方',
      weather_api_host: '專屬 API Host（僅網域）',
      weather_credential_id: '憑證 ID（kid）',
      weather_developer_id: '開發者 ID（iss）',
      weather_project_id: '專案 ID（sub）',
      weather_private_key: 'Ed25519 私鑰（PKCS#8 Base64）',
      weather_proxy: '代理位址（選填）',
      weather_proxy_desc: '填寫後改由代理簽署請求，瀏覽器不再接觸私鑰，也能繞過跨域限制',
      weather_cors_hint: '若瀏覽器出現跨域錯誤，請部署 proxy/cloudflare-worker.js 並填入代理位址',
    } : {}),
    alarm_background_note: '網頁鬧鐘需保持本頁開啟；頁面關閉後瀏覽器不會喚醒它',
    alarm_notification_blocked: '未授予通知權限，到點僅顯示全螢幕提醒',
    update_available: '有新版本可用',
    update_reload: '立即更新',
    settings_applied: '設定已套用',
    install_hint: '可在瀏覽器選單中「加入主畫面」以全螢幕執行',
    calendar_jump_year: '年',
    calendar_jump_month: '月',
    orientation_lock_unsupported: '目前瀏覽器不支援鎖定方向，繼續跟隨視窗尺寸',
    stopwatch_no_laps: '尚無計次',
  },
  en: {
    alarm_add: "Add alarm",
    alarm_alternating: "Alternating weeks",
    alarm_anchor_week: "Starting week (choose any date in it)",
    alarm_big_days: "Long-week workdays (one day off)",
    alarm_choose_days: "Choose at least one day",
    alarm_clear_dates: "Clear dates",
    alarm_cycle_day: "Day %1$d",
    alarm_cycle_length: "Cycle length",
    alarm_cycle_start: "Cycle start date",
    alarm_date_count: "%1$d dates selected",
    alarm_days: "%1$d days",
    alarm_default_ringtone: "Default tone",
    alarm_delete: "Delete alarm",
    alarm_delete_confirm: "Delete this alarm and its scheduled reminders?",
    alarm_edit_title: "Edit alarm",
    alarm_empty: "No alarms yet. Use the button at the bottom right to add one.",
    alarm_excluded_dates: "Skipped dates",
    alarm_extra_dates: "Additional alarm dates",
    alarm_holiday_coverage: "Statutory holidays and adjusted workdays use published 2025–2027 schedules. Unpublished years are not inferred.",
    alarm_holidays: "Mainland China statutory holidays",
    alarm_label: "Label",
    alarm_next_month: "Next month",
    alarm_no_next: "No upcoming alarm date. Check the repeat rule and selected dates.",
    alarm_once: "Once",
    alarm_once_date: "Alarm date",
    alarm_previous_month: "Previous month",
    alarm_random_buttons: "Shuffle alert buttons",
    alarm_repeat: "Repeat",
    alarm_rest_day: "Rest day — no alarm",
    alarm_rest_mode: "Ring on rest days",
    alarm_ringtone: "Ringtone",
    alarm_ringtone_unavailable: "No system ringtone picker is available on this device",
    alarm_settings: "Alarms and timer alerts",
    alarm_volume_snooze: "Snooze with volume keys",
    timing_keep_screen_on: "Keep screen awake while timing",
    countdown_dismiss: "Dismiss timer",
    pomodoro_dismiss: "Stop timer",
    alarm_volume_min: "Starting volume",
    alarm_volume_max: "Ending volume",
    alarm_shift: "Shift cycle",
    alarm_silent: "Silent",
    alarm_small_days: "Short-week workdays (two days off)",
    alarm_snooze: "Snooze",
    alarm_start_big: "Start with a long week",
    alarm_swipe_controls: "Swipe to control alarms",
    alarm_swipe_snoozed: "Rings again in %1$d min",
    alarm_swipe_stopped: "Alarm stopped",
    alarm_swipe_hint: "Drag the alarm to an action and release",
    alarm_tray_note: "Reminders run while ClockMods is in the tray. Overdue reminders are delivered when the app resumes.",
    alarm_vibrate: "Vibrate",
    alarm_volume_ramp: "Rising ring volume",
    alarm_volume_ramp_range: "Volume range %1$d%% – %2$d%%",
    alarm_weekdays: "Days of the week",
    alarm_workdays: "Mainland China statutory workdays",
    countdown_backspace: "Backspace",
    countdown_delete: "Delete timer",
    countdown_label: "Timer label",
    countdown_minute: "+1 min",
    countdown_new: "New countdown",
    countdown_untitled: "Timer %1$d",
    pomodoro_add_step: "Add phase",
    pomodoro_drag: "Drag to reorder",
    pomodoro_duration: "Phase duration",
    pomodoro_edit_sequence: "Edit cycle",
    pomodoro_next: "Next phase",
    pomodoro_remove_step: "Remove phase",
    stopwatch_split: "Lap time",
    stopwatch_total: "Total",
    alarm_set_in: 'Alarm set for %1$s from now.',
    alarm_within_minute: 'Alarm set for less than a minute from now.',
    alarm_duration_day: '%1$d day',
    alarm_duration_hour: '%1$d hr',
    alarm_duration_minute: '%1$d min',
    fullscreen_enter: 'Enter fullscreen',
    fullscreen_exit: 'Exit fullscreen',
    fullscreen_unavailable: 'Fullscreen is unavailable. Check your host or browser permissions.',
    schedule_title: "Schedule",
    schedule_add: "Add event",
    schedule_edit: "Edit event",
    schedule_empty: "No events",
    schedule_all_day: "All day",
    schedule_name: "Event title",
    schedule_time: "Time",
    schedule_choose_time: "Choose time",
    schedule_save: "Save",
    schedule_delete: "Delete",
    schedule_limit: "Up to %1$d events per day",
    schedule_save_error: "Could not save. Check browser storage and try again.",
    schedule_name_required: "Enter an event title",
    use_network_time: 'Use network time',
    use_network_time_desc:
      "Calibrates from the HTTP Date header (about 1s accuracy); uses device time when no valid response is available",
    time_source_url: 'Time source URL',
    time_source_url_hint: 'Empty: use the weather proxy or this site',
    ok: 'OK',
    close: 'Close',
    ...(DIRECT_WEATHER ? {
      weather_credentials_group: 'Weather credentials',
      weather_credentials_desc: 'Stored in this browser only; never sent to a third party',
      weather_api_host: 'Dedicated API host (hostname only)',
      weather_credential_id: 'Credential ID (kid)',
      weather_developer_id: 'Developer ID (iss)',
      weather_project_id: 'Project ID (sub)',
      weather_private_key: 'Ed25519 private key (PKCS#8 Base64)',
      weather_proxy: 'Proxy URL (optional)',
      weather_proxy_desc:
        'With a proxy the request is signed server-side: the browser never holds the key, and CORS is bypassed',
      weather_cors_hint:
        'On a CORS error, deploy proxy/cloudflare-worker.js and enter its URL above',
    } : {}),
    alarm_background_note:
      'A web alarm needs this page to stay open; the browser will not wake it once closed',
    alarm_notification_blocked: 'Notifications are blocked; only the full-screen alert will show',
    update_available: 'A new version is available',
    update_reload: 'Update now',
    settings_applied: 'Settings applied',
    install_hint: 'Use “Add to Home Screen” in your browser menu to run full screen',
    calendar_jump_year: 'Year',
    calendar_jump_month: 'Month',
    orientation_lock_unsupported:
      'This browser cannot lock orientation; the layout continues to follow the window size',
    stopwatch_no_laps: 'No laps yet',
  },
};

type Listener = () => void;
const listeners = new Set<Listener>();

let current = prefs.getClockLanguage();

export function language(): string {
  return current;
}

/** Applies a new interface language and notifies every subscriber to re-render. */
export function setLanguage(value: string): void {
  document.documentElement.lang = htmlLang(value);
  if (value === current) return;
  current = value;
  document.documentElement.lang = htmlLang(value);
  for (const listener of listeners) listener();
}

/** Re-reads the stored language (used after the settings panel applies changes). */
export function refreshLanguage(): void {
  setLanguage(prefs.getClockLanguage());
}

export function onLanguageChange(listener: Listener): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function htmlLang(value: string): string {
  if (value === LANGUAGE_ENGLISH) return 'en';
  if (value === LANGUAGE_TRADITIONAL) return 'zh-Hant';
  return 'zh-Hans';
}

/** Looks up `key` for the active language and substitutes `%n$s` placeholders. */
export function t(key: MessageKey | string, ...args: (string | number)[]): string {
  const template =
    WEB_MESSAGES[current]?.[key] ??
    MESSAGES[current]?.[key] ??
    WEB_MESSAGES[LANGUAGE_SIMPLIFIED]?.[key] ??
    MESSAGES[LANGUAGE_SIMPLIFIED]?.[key] ??
    key;
  return pangu(substitute(template, args));
}

/** Looks up a string array (region names, weekday names, forecast labels). */
export function ta(key: ArrayKey | string): string[] {
  const values = ARRAYS[current]?.[key] ?? ARRAYS[LANGUAGE_SIMPLIFIED]?.[key] ?? [];
  return values.map(pangu);
}

function substitute(template: string, args: (string | number)[]): string {
  if (!args.length) return template.replace(/%%/g, '%');
  return template.replace(/%%|%(\d+)\$[sd]/g, (match, index) => {
    if (match === '%%') return '%';
    const value = args[Number(index) - 1];
    return value === undefined ? '' : String(value);
  });
}

/** Maps a stored interface-language code to the date-formatter language. */
export function dateLang(clockLanguage: string = current): Lang {
  if (clockLanguage === LANGUAGE_ENGLISH) return 'english';
  if (clockLanguage === LANGUAGE_TRADITIONAL) return 'traditional';
  return 'chinese';
}

/** Maps the interface language to the QWeather `lang` query value. */
export function apiLang(clockLanguage: string = current): string {
  if (clockLanguage === LANGUAGE_ENGLISH) return 'en';
  if (clockLanguage === LANGUAGE_TRADITIONAL) return 'zh-hant';
  return 'zh';
}

/** BCP 47 tag for `Intl` formatting. */
export function intlLocale(clockLanguage: string = current): string {
  if (clockLanguage === LANGUAGE_ENGLISH) return 'en-US';
  if (clockLanguage === LANGUAGE_TRADITIONAL) return 'zh-Hant';
  return 'zh-Hans';
}
