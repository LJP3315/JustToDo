package com.lyon.justtodo.ui.detail

import com.lyon.justtodo.domain.model.TaskChangeType
import com.lyon.justtodo.domain.model.TaskHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 历史时间线文案映射（T42）的纯函数测试。
 *
 * 重点：界面不能出现原始英文 change_type 或编辑快照原文；
 * 状态流转要翻译成「开始任务 / 完成任务 / 重开任务」。
 */
class HistoryFormatterTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val changedAt: Long = millisOf(2026, 12, 9, 15, 30)

    private fun millisOf(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun history(
        changeType: String,
        fromValue: String? = null,
        toValue: String? = null,
        remark: String? = null,
        changedAt: Long = this.changedAt,
    ): TaskHistory = TaskHistory(
        id = 1L,
        taskId = 1L,
        changeType = changeType,
        fromValue = fromValue,
        toValue = toValue,
        changedAt = changedAt,
        remark = remark,
    )

    @Test
    fun create_showsChineseTitleAndInitialStatus() {
        val display = HistoryFormatter.describe(history(TaskChangeType.CREATE, toValue = "0"))

        assertEquals("创建任务", display.title)
        assertEquals("初始状态：未开始", display.detail)
        assertEquals(HistoryIcon.CREATE, display.icon)
    }

    @Test
    fun statusTransitions_areTranslatedToBusinessActions() {
        val start = HistoryFormatter.describe(
            history(TaskChangeType.STATUS, fromValue = "0", toValue = "1")
        )
        assertEquals("开始任务", start.title)
        assertEquals("未开始 → 进行中", start.detail)
        assertEquals(HistoryIcon.START, start.icon)

        val completeFromNotStarted = HistoryFormatter.describe(
            history(TaskChangeType.STATUS, fromValue = "0", toValue = "2")
        )
        assertEquals("完成任务", completeFromNotStarted.title)

        val complete = HistoryFormatter.describe(
            history(TaskChangeType.STATUS, fromValue = "1", toValue = "2")
        )
        assertEquals("完成任务", complete.title)
        assertEquals("进行中 → 已完成", complete.detail)
        assertEquals(HistoryIcon.COMPLETE, complete.icon)

        val reopen = HistoryFormatter.describe(
            history(TaskChangeType.STATUS, fromValue = "2", toValue = "1")
        )
        assertEquals("重开任务", reopen.title)
        assertEquals("已完成 → 进行中", reopen.detail)
        assertEquals(HistoryIcon.REOPEN, reopen.icon)
    }

    @Test
    fun unknownStatusTransition_usesChineseFallbackLabel() {
        val display = HistoryFormatter.describe(
            history(TaskChangeType.STATUS, fromValue = "7", toValue = "2")
        )

        assertEquals("完成任务", display.title)
        assertEquals("未知状态 → 已完成", display.detail)
    }

    @Test
    fun edit_translatesFieldDifferencesToChinese() {
        val dueAt = millisOf(2026, 12, 9, 18, 0)
        val from = "title=旧标题; note=旧备注; categoryId=1; dueAt=null; " +
            "remindOffsetMin=null; priority=0"
        val to = "title=新标题; note=旧备注; categoryId=2; dueAt=$dueAt; " +
            "remindOffsetMin=10; priority=2"

        val display = HistoryFormatter.describe(
            history(TaskChangeType.EDIT, fromValue = from, toValue = to),
            categoryNames = mapOf(1L to "工作", 2L to "学习"),
            zone = zone,
        )

        assertEquals("编辑任务", display.title)
        assertEquals(HistoryIcon.EDIT, display.icon)
        val detail = display.detail!!
        assertFalse(detail.contains("title="))
        assertFalse(detail.contains("categoryId="))
        assertFalse(detail.contains("remindOffsetMin="))
        assertTrue(detail.contains("标题：「旧标题」→「新标题」"))
        assertTrue(detail.contains("分类：工作 → 学习"))
        assertTrue(detail.contains("到期时间：无到期时间 → 2026-12-09 18:00"))
        assertTrue(detail.contains("提醒：跟随默认 → 提前 10 分钟"))
        assertTrue(detail.contains("优先级：低 → 高"))
        // note 未变化时不出现
        assertFalse(detail.contains("备注"))
    }

    @Test
    fun edit_malformedSnapshot_fallsBackToGenericDetail() {
        val display = HistoryFormatter.describe(
            history(TaskChangeType.EDIT, fromValue = "not-a-snapshot", toValue = null)
        )

        assertEquals("编辑任务", display.title)
        assertEquals("任务信息已更新", display.detail)
    }

    @Test
    fun edit_removedNote_showsNoNotePlaceholder() {
        val from = "title=任务; note=要删掉的备注; categoryId=1; dueAt=null; " +
            "remindOffsetMin=null; priority=1"
        val to = "title=任务; note=; categoryId=1; dueAt=null; " +
            "remindOffsetMin=null; priority=1"

        val display = HistoryFormatter.describe(
            history(TaskChangeType.EDIT, fromValue = from, toValue = to),
            categoryNames = mapOf(1L to "工作"),
            zone = zone,
        )

        assertEquals("备注：「要删掉的备注」 → 无", display.detail)
    }

    @Test
    fun remindAndSnooze_showReminderStateChange() {
        val remind = HistoryFormatter.describe(
            history(TaskChangeType.REMIND, fromValue = "0", toValue = "1")
        )
        assertEquals("提醒已发送", remind.title)
        assertEquals("提醒状态：未提醒 → 已提醒", remind.detail)
        assertEquals(HistoryIcon.REMIND, remind.icon)

        val snooze = HistoryFormatter.describe(
            history(TaskChangeType.SNOOZE, fromValue = "1", toValue = "0", remark = "稍后 10 分钟")
        )
        assertEquals("稍后提醒", snooze.title)
        assertEquals("稍后 10 分钟（提醒状态：已提醒 → 未提醒）", snooze.detail)
        assertEquals(HistoryIcon.SNOOZE, snooze.icon)

        val snoozeWithoutRemark = HistoryFormatter.describe(
            history(TaskChangeType.SNOOZE, fromValue = "1", toValue = "0")
        )
        assertEquals("提醒状态：已提醒 → 未提醒", snoozeWithoutRemark.detail)
    }

    @Test
    fun remind_unknownRawValue_showsUnknown() {
        val display = HistoryFormatter.describe(
            history(TaskChangeType.REMIND, fromValue = "9", toValue = null)
        )

        assertEquals("提醒状态：未知 → 未知", display.detail)
    }

    @Test
    fun deleteAndRestore_showChineseTitles() {
        val delete = HistoryFormatter.describe(
            history(TaskChangeType.DELETE, fromValue = "0", toValue = "1")
        )
        assertEquals("删除任务", delete.title)
        assertEquals(HistoryIcon.DELETE, delete.icon)

        val restore = HistoryFormatter.describe(
            history(TaskChangeType.RESTORE, fromValue = "1", toValue = "0")
        )
        assertEquals("恢复任务", restore.title)
        assertEquals(HistoryIcon.RESTORE, restore.icon)
    }

    @Test
    fun repeatAndRepeatEnd_showChineseTitles() {
        val repeat = HistoryFormatter.describe(
            history(
                TaskChangeType.REPEAT,
                fromValue = "1000",
                toValue = "2000",
                remark = "下一次：03-02 08:00",
            )
        )
        assertEquals("生成下一次任务", repeat.title)
        assertEquals("下一次：03-02 08:00", repeat.detail)
        assertEquals(HistoryIcon.REPEAT, repeat.icon)

        val end = HistoryFormatter.describe(
            history(TaskChangeType.REPEAT_END, fromValue = "FREQ=DAILY", toValue = null)
        )
        assertEquals("结束重复", end.title)
        assertEquals("该任务不再自动生成下一次", end.detail)
        assertEquals(HistoryIcon.REPEAT_END, end.icon)
    }

    @Test
    fun edit_repeatRuleChange_isTranslatedToChinese() {
        val from = "title=晨读; note=; categoryId=1; dueAt=null; " +
            "remindOffsetMin=null; priority=1; repeatRule=null"
        val to = "title=晨读; note=; categoryId=1; dueAt=null; " +
            "remindOffsetMin=null; priority=1; repeatRule=FREQ=WEEKLY;BYDAY=MO,WE"

        val display = HistoryFormatter.describe(
            history(TaskChangeType.EDIT, fromValue = from, toValue = to),
            categoryNames = mapOf(1L to "学习"),
            zone = zone,
        )

        assertEquals("重复：不重复 → 每周一、周三", display.detail)
    }

    @Test
    fun unknownChangeType_usesGenericFallbackAndRemark() {
        val display = HistoryFormatter.describe(
            history("sync", remark = "来自云端")
        )

        assertEquals("任务变更", display.title)
        assertEquals("来自云端", display.detail)
        assertEquals(HistoryIcon.OTHER, display.icon)
    }

    @Test
    fun formatFullDateTime_usesFullDatePattern() {
        assertEquals("2026-12-09 15:30", formatFullDateTime(changedAt, zone))
    }

    @Test
    fun describe_neverReturnsEnglishChangeTypeAsTitle() {
        val types = listOf(
            TaskChangeType.CREATE,
            TaskChangeType.EDIT,
            TaskChangeType.STATUS,
            TaskChangeType.REMIND,
            TaskChangeType.SNOOZE,
            TaskChangeType.DELETE,
            TaskChangeType.RESTORE,
            TaskChangeType.REPEAT,
            TaskChangeType.REPEAT_END,
        )

        for (type in types) {
            val display = HistoryFormatter.describe(history(type))
            assertFalse("原始类型 $type 不应直接展示", display.title == type)
            assertFalse(display.title.contains(type))
        }
    }
}
