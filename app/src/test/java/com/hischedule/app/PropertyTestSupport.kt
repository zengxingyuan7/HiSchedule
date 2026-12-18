package com.hischedule.app

import kotlin.random.Random

/**
 * 随机化属性测试（property-based testing）工具。
 *
 * 普通单测写「输入 A 得到 B」，只能覆盖手写的那几个例子；属性测试写「对任何输入都必须成立的规律」，
 * 再由本工具随机造几百组输入去撞。适用场景：输入空间大到没法穷举、但结果必须满足某条硬约束的地方
 * （撞课判定、周次表达式、备份 JSON 往返、教务文本解析）。
 *
 * 用法：
 * ```
 * PropertyTestSupport.forAll("撞课判定", trials = 300, seed = 0xC0FFEEL) { rng, _ ->
 *     // 用 rng 造输入，用 assert* 断规律
 * }
 * ```
 *
 * 失败时抛出 `AssertionError`，消息里带「第几次试验 / 种子」。**种子是固定的**，
 * 所以失败必然能在同一组输入上复现——不会像纯随机那样找不着案发现场。
 * 想换一批输入就换 `seed`；想扩大覆盖就加 `trials`。
 *
 * 什么时候别用：结果本身是「某几个具体值」的查表逻辑，或者被测代码带 IO / 全局可变状态。
 */
object PropertyTestSupport {

    /** 默认种子：改了它等于换一批输入，前提是上一次已经全绿。 */
    const val DEFAULT_SEED: Long = 0x5EED_2026L

    fun forAll(
        name: String,
        trials: Int = 250,
        seed: Long = DEFAULT_SEED,
        property: (Random, Int) -> Unit,
    ) {
        require(trials > 0) { "trials 必须为正数" }
        val rng = Random(seed)
        for (trial in 1..trials) {
            try {
                property(rng, trial)
            } catch (t: Throwable) {
                // 包一层：把「哪个属性、第几次、哪颗种子」写进消息，
                // 否则几十个 forAll 一起跑时分不清是谁炸的。
                throw AssertionError(
                    "属性「$name」第 $trial/$trials 次试验失败（seed=$seed）：${t.message}",
                    t,
                )
            }
        }
    }
}
