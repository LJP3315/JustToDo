package com.lyon.justtodo.ui.detail

import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.TaskChangeType
import com.lyon.justtodo.domain.model.TaskHistory
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.TaskStatusRules
import com.lyon.justtodo.ui.theme.PriorityStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 历史时间线图标类别；界面层据此选择具体的 Material 图标与颜色。 */
enum class HistoryIcon {
    CREATE,
    EDIT,
    START,
    COMPLETE,
    REOPEN,
    REMIND,
    SNOOZE,
    DELETE,
    RESTORE,
    REPEAT,
    REPEAT_END,
    OTHER,
}

/**
 * 历史记录的可读文案（T42）。
 *
 * @property title 中文标题，如「创建任务」「重开任务」
 * @property detail 中文详情（前后值、编辑差异等），可能为空
 * @property icon 时间线图标类别
 */
data class HistoryDisplay(
    val title: String,
    val detail: String? = null,
    val icon: HistoryIcon = HistoryIcon.OTHER,
)

private val FULL_DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** 详情页/时间线统一使用的完整时间格式：yyyy-MM-dd HH:mm。 */
internal fun formatFullDateTime(
    millis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String = Instant.ofEpochMilli(millis).atZone(zone).format(FULL_DATE_TIME_FORMATTER)

/**
 * 历史文案映射（T42）：把数据库里的英文 change_type 与原始值翻译成中文，
 * 界面时间线不直接展示 create/edit/status 等原始英文（也不泄露编辑快照）。
 */
internal object HistoryFormatter {

    fun describe(
        history: TaskHistory,
        categoryNames: Map<Long, String> = emptyMap(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): HistoryDisplay = when (history.changeType) {
        TaskChangeType.CREATE -> HistoryDisplay(
            title = "创建任务",
            detail = "初始状态：${statusLabel(history.toValue) ?: "未开始"}",
            icon = HistoryIcon.CREATE,
        )

        TaskChangeType.EDIT -> HistoryDisplay(
            title = "编辑任务",
            detail = describeEdit(history.fromValue, history.toValue, categoryNames, zone),
            icon = HistoryIcon.EDIT,
        )

        TaskChangeType.STATUS -> describeStatus(history.fromValue, history.toValue)

        TaskChangeType.REMIND -> HistoryDisplay(
            title = "提醒已发送",
            detail = "提醒状态：${remindLabel(history.fromValue)} → ${remindLabel(history.toValue)}",
            icon = HistoryIcon.REMIND,
        )

        TaskChangeType.SNOOZE -> HistoryDisplay(
            title = "稍后提醒",
            detail = describeSnooze(history),
            icon = HistoryIcon.SNOOZE,
        )

        TaskChangeType.DELETE -> HistoryDisplay(
            title = "删除任务",
            detail = "任务已删除（可撤销恢复）",
            icon = HistoryIcon.DELETE,
        )

        TaskChangeType.RESTORE -> HistoryDisplay(
            title = "恢复任务",
            detail = "任务已恢复到列表",
            icon = HistoryIcon.RESTORE,
        )

        TaskChangeType.REPEAT -> HistoryDisplay(
            title = "生成下一次任务",
            detail = history.remark?.takeIf { it.isNotBlank() },
            icon = HistoryIcon.REPEAT,
        )

        TaskChangeType.REPEAT_END -> HistoryDisplay(
            title = "结束重复",
            detail = history.remark?.takeIf { it.isNotBlank() } ?: "该任务不再自动生成下一次",
            icon = HistoryIcon.REPEAT_END,
        )

        else -> HistoryDisplay(
            title = "任务变更",
            detail = history.remark?.takeIf { it.isNotBlank() },
            icon = HistoryIcon.OTHER,
        )
    }

    private fun describeStatus(fromValue: String?, toValue: String?): HistoryDisplay {
        val from = fromValue?.toIntOrNull()
        val to = toValue?.toIntOrNull()
        val transition = if (from != null && to != null) {
            "${TaskStatusRules.labelOf(from)} → ${TaskStatusRules.labelOf(to)}"
        } else {
            null
        }
        return when {
            from == TaskStatus.NOT_STARTED && to == TaskStatus.IN_PROGRESS ->
                HistoryDisplay(title = "开始任务", detail = transition, icon = HistoryIcon.START)

            to == TaskStatus.COMPLETED && from != null && from != TaskStatus.COMPLETED ->
                HistoryDisplay(title = "完成任务", detail = transition, icon = HistoryIcon.COMPLETE)

            from == TaskStatus.COMPLETED && to == TaskStatus.IN_PROGRESS ->
                HistoryDisplay(title = "重开任务", detail = transition, icon = HistoryIcon.REOPEN)

            else -> HistoryDisplay(title = "状态变更", detail = transition, icon = HistoryIcon.OTHER)
        }
    }

    private fun describeSnooze(history: TaskHistory): String {
        val stateChange = "提醒状态：${remindLabel(history.fromValue)} → ${remindLabel(history.toValue)}"
        val remark = history.remark?.trim().orEmpty()
        return if (remark.isEmpty()) stateChange else "$remark（$stateChange）"
    }

    private fun describeEdit(
        rawFrom: String?,
        rawTo: String?,
        categoryNames: Map<Long, String>,
        zone: ZoneId,
    ): String {
        val from = parseSnapshot(rawFrom) ?: return FALLBACK_EDIT_DETAIL
        val to = parseSnapshot(rawTo) ?: return FALLBACK_EDIT_DETAIL
        val changes = mutableListOf<String>()
        if (from.title != to.title) {
            changes += "标题：「${from.title}」→「${to.title}」"
        }
        if (from.note != to.note) {
            changes += "备注：${noteBrief(from.note)} → ${noteBrief(to.note)}"
        }
        if (from.categoryId != to.categoryId) {
            changes += "分类：${categoryName(categoryNames, from.categoryId)} → " +
                categoryName(categoryNames, to.categoryId)
        }
        if (from.dueAt != to.dueAt) {
            changes += "到期时间：${dueLabel(from.dueAt, zone)} → ${dueLabel(to.dueAt, zone)}"
        }
        if (from.remindOffsetMin != to.remindOffsetMin) {
            changes += "提醒：${remindOffsetLabel(from.remindOffsetMin)} → " +
                remindOffsetLabel(to.remindOffsetMin)
        }
        if (from.priority != to.priority) {
            changes += "优先级：${PriorityStyle.labelOf(from.priority)} → " +
                PriorityStyle.labelOf(to.priority)
        }
        if (from.repeatRule != to.repeatRule) {
            changes += "重复：${repeatLabel(from.repeatRule)} → ${repeatLabel(to.repeatRule)}"
        }
        return if (changes.isEmpty()) FALLBACK_EDIT_DETAIL else changes.joinToString("；")
    }

    private fun statusLabel(raw: String?): String? =
        raw?.toIntOrNull()?.let(TaskStatusRules::labelOf)

    private fun remindLabel(raw: String?): String = when (raw?.toIntOrNull()) {
        0 -> "未提醒"
        1 -> "已提醒"
        2 -> "已错过"
        else -> "未知"
    }

    private fun categoryName(categoryNames: Map<Long, String>, id: Long): String =
        categoryNames[id] ?: "未分类"

    private fun noteBrief(note: String): String {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return "无"
        val brief = if (trimmed.length > MAX_NOTE_BRIEF) {
            trimmed.take(MAX_NOTE_BRIEF) + "…"
        } else {
            trimmed
        }
        return "「$brief」"
    }

    private fun dueLabel(dueAt: Long?, zone: ZoneId): String =
        if (dueAt == null) "无到期时间" else formatFullDateTime(dueAt, zone)

    private fun remindOffsetLabel(offsetMin: Int?): String = when {
        offsetMin == null -> "跟随默认"
        offsetMin == 0 -> "到期时提醒"
        else -> "提前 $offsetMin 分钟"
    }

    private fun repeatLabel(raw: String?): String =
        RepeatRule.parse(raw)?.describe() ?: "不重复"

    private const val MAX_NOTE_BRIEF = 10
    private const val FALLBACK_EDIT_DETAIL = "任务信息已更新"
}

/** 编辑历史的前后值快照（与 TaskDao.snapshotOf 的格式保持一致）。 */
private data class TaskSnapshot(
    val title: String,
    val note: String,
    val categoryId: Long,
    val dueAt: Long?,
    val remindOffsetMin: Int?,
    val priority: Int,
    val repeatRule: String?,
)

/**
 * 快照格式：`title=…; note=…; categoryId=…; dueAt=…; remindOffsetMin=…; priority=…; repeatRule=…`。
 *
 * repeatRule 是最后一段且可能自带分号（FREQ=WEEKLY;BYDAY=MO），
 * 因此用贪婪匹配把剩余内容整体交给它；旧版本没有 repeatRule 段时按「不重复」兼容。
 */
private val SNAPSHOT_REGEX = Regex(
    "^title=(.*); note=(.*); categoryId=(\\d+); dueAt=([^;]*); " +
        "remindOffsetMin=([^;]*); priority=(\\d+)(?:; repeatRule=(.*))?$"
)

private fun parseSnapshot(raw: String?): TaskSnapshot? {
    if (raw == null) return null
    val match = SNAPSHOT_REGEX.matchEntire(raw) ?: return null
    val dueRaw = match.groupValues[4]
    val remindRaw = match.groupValues[5]
    val repeatRaw = match.groupValues[7]
    return TaskSnapshot(
        title = match.groupValues[1],
        note = match.groupValues[2],
        categoryId = match.groupValues[3].toLongOrNull() ?: return null,
        dueAt = if (dueRaw == "null") null else dueRaw.toLongOrNull() ?: return null,
        remindOffsetMin = if (remindRaw == "null") null else remindRaw.toIntOrNull() ?: return null,
        priority = match.groupValues[6].toIntOrNull() ?: return null,
        repeatRule = repeatRaw.takeIf { it.isNotEmpty() && it != "null" },
    )
}
