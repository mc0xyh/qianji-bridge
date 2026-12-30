package com.mc0xy.qianjibridge.qianji

import kotlinx.serialization.Serializable

/**
 * 钱迹账单数据模型。
 * type 取值见 https://docs.qianjiapp.com/plugin/auto_tasker.html
 * 0支出 1收入 2转账 3信用卡还款 5报销
 */
@Serializable
data class Bill(
    val type: Int = TYPE_EXPENSE,
    val money: String = "",
    val time: String? = null,
    val remark: String? = null,
    val catename: String? = null,
    val bookname: String? = null,
    val accountname: String? = null,
    val accountname2: String? = null,
    val fee: String? = null,
    val coupon: String? = null,
    val tags: List<String> = emptyList(),
) {
    companion object {
        const val TYPE_EXPENSE = 0
        const val TYPE_INCOME = 1
        const val TYPE_TRANSFER = 2
        const val TYPE_REPAYMENT = 3
        const val TYPE_REIMBURSE = 5

        /** 编辑页 TabRow 的顺序 */
        val TAB_TYPES = listOf(TYPE_EXPENSE, TYPE_INCOME, TYPE_TRANSFER, TYPE_REPAYMENT, TYPE_REIMBURSE)
        val TAB_NAMES = listOf("支出", "收入", "转账", "还款", "报销")

        fun nameOf(type: Int): String = when (type) {
            TYPE_EXPENSE -> "支出"
            TYPE_INCOME -> "收入"
            TYPE_TRANSFER -> "转账"
            TYPE_REPAYMENT -> "还款"
            TYPE_REIMBURSE -> "报销"
            else -> "未知"
        }

        /** 是否需要转入账户 accountname2 */
        fun needsSecondAccount(type: Int): Boolean = type == TYPE_TRANSFER || type == TYPE_REPAYMENT
    }
}

/** 展示用分类文本：一二级分隔符 /::/ 转为「 · 」（用于历史卡片、通知等只读展示场景） */
val Bill.displayCatename: String
    get() = catename?.trim()?.takeIf { it.isNotEmpty() }?.replace("/::/", " · ").orEmpty()

/**
 * 编辑提交还原：把展示分隔符「·」（允许两侧有或没有空格）还原为钱迹文档要求的 /::/
 * （https://docs.qianjiapp.com/plugin/auto_tasker.html：catename 一二级用 /::/ 分隔）。
 * 已是 /::/ 的输入不受影响。
 */
fun String.toQianjiCatename(): String =
    replace(Regex("""\s*·\s*"""), "/::/").trim()
