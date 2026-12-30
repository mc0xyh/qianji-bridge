package com.mc0xy.qianjibridge

import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.qianji.displayCatename
import com.mc0xy.qianjibridge.qianji.toQianjiCatename
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class DeeplinkBuilderTest {

    /** 把 deeplink 的 query 解析成参数表（已 URL 解码） */
    private fun parseParams(deeplink: String): Map<String, String> =
        deeplink.removePrefix(QianjiDeeplink.PREFIX)
            .split('&')
            .filter { it.contains('=') }
            .associate {
                val (k, v) = it.split('=', limit = 2)
                k to URLDecoder.decode(v, Charsets.UTF_8.name())
            }

    @Test
    fun `build minimal bill`() {
        val deeplink = QianjiDeeplink.build(Bill(money = "26.5", catename = "咖啡"))
        assertTrue(deeplink.startsWith("qianji://publicapi/addbill?"))
        val params = parseParams(deeplink)
        assertEquals("0", params["type"])
        assertEquals("26.5", params["money"])
        assertEquals("咖啡", params["catename"])
    }

    @Test
    fun `build encodes space and keeps catename separator`() {
        val bill = Bill(money = "10", catename = "三餐/::/午餐", remark = "在星巴克购买咖啡", tags = listOf("早餐", "咖啡"))
        val deeplink = QianjiDeeplink.build(bill)
        // 一二级分隔符 /::/ 保持原样（未被二次编码）
        assertTrue(deeplink.contains("/::/"))
        // 空格编码为 %20 而不是 +
        assertFalse(deeplink.contains("+"))
        val params = parseParams(deeplink)
        assertEquals("在星巴克购买咖啡", params["remark"])
        assertEquals("早餐,咖啡", params["tags"])
    }

    @Test
    fun `build full bill with all params`() {
        val bill = Bill(
            type = Bill.TYPE_EXPENSE,
            money = "26.5",
            time = "2020-01-31 12:30:00",
            remark = "在星巴克购买咖啡",
            catename = "咖啡",
            bookname = "日常账本",
            accountname = "微信",
            tags = listOf("早餐", "咖啡"),
        )
        val deeplink = QianjiDeeplink.build(bill, showResult = false)
        val params = parseParams(deeplink)
        assertEquals("2020-01-31 12:30:00", params["time"])
        assertEquals("日常账本", params["bookname"])
        assertEquals("微信", params["accountname"])
        assertEquals("0", params["showresult"])
    }

    @Test
    fun `validate rejects empty money`() {
        assertTrue(QianjiDeeplink.validate(Bill(money = "")).isNotEmpty())
    }

    @Test
    fun `validate rejects zero and negative money`() {
        assertTrue(QianjiDeeplink.validate(Bill(money = "0")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(money = "-5")).isNotEmpty())
    }

    @Test
    fun `validate rejects money with more than two decimals`() {
        assertTrue(QianjiDeeplink.validate(Bill(money = "1.234")).isNotEmpty())
    }

    @Test
    fun `validate rejects bad time format`() {
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", time = "2020-01-31")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", time = "2020-01-31T12:30:00")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", time = "2020-01-31 12:30:00")).isEmpty())
    }

    @Test
    fun `validate transfer requires two accounts`() {
        assertTrue(QianjiDeeplink.validate(Bill(type = Bill.TYPE_TRANSFER, money = "10")).isNotEmpty())
        assertTrue(
            QianjiDeeplink.validate(
                Bill(
                    type = Bill.TYPE_TRANSFER,
                    money = "10",
                    accountname = "微信",
                    accountname2 = "招行信用卡",
                ),
            ).isEmpty(),
        )
    }

    @Test
    fun `validate fee must be positive and less than money`() {
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", fee = "0")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", fee = "12")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(money = "10", fee = "1.5")).isEmpty())
    }

    @Test
    fun `validate rejects unknown type`() {
        assertTrue(QianjiDeeplink.validate(Bill(type = 4, money = "10")).isNotEmpty())
        assertTrue(QianjiDeeplink.validate(Bill(type = Bill.TYPE_REIMBURSE, money = "10")).isEmpty())
    }

    @Test
    fun `build transfer includes both accounts`() {
        val deeplink = QianjiDeeplink.build(
            Bill(
                type = Bill.TYPE_TRANSFER,
                money = "26.5",
                accountname = "微信",
                accountname2 = "招行信用卡",
                fee = "0.5",
            ),
        )
        val params = parseParams(deeplink)
        assertEquals("2", params["type"])
        assertEquals("招行信用卡", params["accountname2"])
        assertEquals("0.5", params["fee"])
    }

    @Test
    fun `toQianjiCatename restores display separator`() {
        // 展示形态（加载时 /::/ 转出的「 · 」）还原为文档要求的 /::/
        assertEquals("三餐/::/午餐", "三餐 · 午餐".toQianjiCatename())
        // 用户手输的无空格、单侧空格写法
        assertEquals("三餐/::/午餐", "三餐·午餐".toQianjiCatename())
        assertEquals("三餐/::/午餐", "三餐 ·午餐".toQianjiCatename())
        // 已是 /::/ 不受影响，一级分类不变
        assertEquals("三餐/::/午餐", "三餐/::/午餐".toQianjiCatename())
        assertEquals("咖啡", "咖啡".toQianjiCatename())
        // 首尾空格去除
        assertEquals("咖啡", " 咖啡 ".toQianjiCatename())
    }

    @Test
    fun `displayCatename roundtrip keeps qianji format in deeplink`() {
        val bill = Bill(money = "20", catename = "三餐/::/午餐")
        // 展示 → 还原 得到原文
        assertEquals("三餐 · 午餐", bill.displayCatename)
        assertEquals("三餐/::/午餐", bill.displayCatename.toQianjiCatename())
        // 还原后构建的 deeplink 仍携带 /::/（符合钱迹文档）
        val restored = bill.copy(catename = bill.displayCatename.toQianjiCatename())
        val params = parseParams(QianjiDeeplink.build(restored))
        assertEquals("三餐/::/午餐", params["catename"])
    }

    @Test
    fun `transfer omits catename and fee omits coupon`() {
        val deeplink = QianjiDeeplink.build(
            Bill(
                type = Bill.TYPE_TRANSFER,
                money = "100",
                catename = "转账",
                accountname = "微信",
                accountname2 = "招行",
                fee = "1",
                coupon = "5",
            ),
        )
        val params = parseParams(deeplink)
        assertFalse("转账不应携带 catename", params.containsKey("catename"))
        assertEquals("1", params["fee"])
        assertFalse("存在 fee 时不应携带 coupon", params.containsKey("coupon"))
    }
}
