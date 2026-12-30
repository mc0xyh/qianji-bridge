package com.mc0xy.qianjibridge.qianji

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/**
 * 钱迹自动化记账 deeplink 构建器。
 * 固定前缀 qianji://publicapi/addbill? 后拼接参数。
 */
object QianjiDeeplink {

    const val PREFIX = "qianji://publicapi/addbill?"

    private val MONEY_REGEX = Regex("""\d+(\.\d{1,2})?""")
    private val TIME_REGEX = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")

    private val VALID_TYPES = setOf(
        Bill.TYPE_EXPENSE, Bill.TYPE_INCOME, Bill.TYPE_TRANSFER,
        Bill.TYPE_REPAYMENT, Bill.TYPE_REIMBURSE,
    )

    /** 返回校验错误列表，为空表示通过 */
    fun validate(bill: Bill): List<String> {
        val errors = mutableListOf<String>()
        if (bill.type !in VALID_TYPES) errors.add("账单类型不合法：${bill.type}")
        val money = bill.money.trim()
        if (money.isEmpty()) {
            errors.add("金额不能为空")
        } else if (!MONEY_REGEX.matches(money)) {
            errors.add("金额格式不正确（最多两位小数且大于 0）：$money")
        } else if ((money.toDoubleOrNull() ?: 0.0) <= 0.0) {
            errors.add("金额必须大于 0")
        }
        bill.time?.trim()?.takeIf { it.isNotEmpty() }?.let { t ->
            if (!TIME_REGEX.matches(t)) errors.add("时间格式必须为 yyyy-MM-dd HH:mm:ss：$t")
        }
        if (Bill.needsSecondAccount(bill.type)) {
            if (bill.accountname.isNullOrBlank()) errors.add("转账/还款必须填写转出账户")
            if (bill.accountname2.isNullOrBlank()) errors.add("转账/还款必须填写转入账户")
        }
        bill.fee?.trim()?.takeIf { it.isNotEmpty() }?.let { feeStr ->
            val fee = feeStr.toDoubleOrNull()
            val m = bill.money.toDoubleOrNull()
            when {
                fee == null -> errors.add("手续费格式不正确：$feeStr")
                fee <= 0.0 -> errors.add("手续费必须大于 0")
                m != null && fee > m -> errors.add("手续费不能大于金额")
            }
        }
        bill.coupon?.trim()?.takeIf { it.isNotEmpty() }?.let { couponStr ->
            val coupon = couponStr.toDoubleOrNull()
            val m = bill.money.toDoubleOrNull()
            when {
                coupon == null -> errors.add("优惠券格式不正确：$couponStr")
                coupon <= 0.0 -> errors.add("优惠券必须大于 0")
                m != null && coupon > m -> errors.add("优惠券不能大于金额（money 含优惠券部分）")
            }
        }
        return errors
    }

    /** 构建完整的钱迹 deeplink（调用前先用 [validate] 校验） */
    fun build(bill: Bill, showResult: Boolean = true): String {
        val sb = StringBuilder(PREFIX)
        fun append(key: String, value: String?, keepPathAndColon: Boolean = false) {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) return
            if (sb.length > PREFIX.length) sb.append('&')
            sb.append(key).append('=').append(if (keepPathAndColon) encodeKeepPathAndColon(v) else encode(v))
        }
        val isTransferOrRepay = Bill.needsSecondAccount(bill.type)
        val hasFee = !bill.fee.isNullOrBlank()
        append("type", bill.type.toString())
        append("money", bill.money)
        append("time", bill.time, keepPathAndColon = true)
        append("remark", bill.remark)
        // 官方文档：转账或还款不需要 catename
        if (!isTransferOrRepay) {
            append("catename", bill.catename, keepPathAndColon = true)
        }
        append("bookname", bill.bookname)
        append("accountname", bill.accountname)
        if (isTransferOrRepay) {
            append("accountname2", bill.accountname2)
            append("fee", bill.fee)
        }
        // 官方文档：已有 fee 时 coupon 会被忽略
        if (!hasFee) {
            append("coupon", bill.coupon)
        }
        append("showresult", if (showResult) "1" else "0")
        append("tags", bill.tags.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","))
        return sb.toString()
    }

    /** 标准 URL 编码，空格编码为 %20 */
    internal fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
            .replace("+", "%20")

    /** 仅用于 catename（/::/ 分隔符）与 time（:），保留 / 和 : 原样 */
    private fun encodeKeepPathAndColon(value: String): String =
        encode(value)
            .replace("%2F", "/")
            .replace("%3A", ":")

    /** 唤起钱迹记账，返回是否成功 */
    fun send(context: Context, deeplink: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deeplink))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}
