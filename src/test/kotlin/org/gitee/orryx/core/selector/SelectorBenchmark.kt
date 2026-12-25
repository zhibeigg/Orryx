package org.gitee.orryx.core.selector

import org.gitee.orryx.core.parser.SelectorExpressions
import org.gitee.orryx.core.selector.geometry.nearestWithin
import kotlin.random.Random
import kotlin.system.measureNanoTime

/** 在 IDE 运行 main。仅比较词法解析和选取算法，不包含 Bukkit 世界查询及网络耗时。 */
object SelectorBenchmark {
    @Volatile
    private var sink = 0

    private class Token(val reverse: Boolean, val head: String, val body: MutableList<String>)

    private fun splitTokens(text: String): List<Token> {
        val tokens = mutableListOf<Token>()
        text.trim().split(" ").forEach {
            when {
                it.startsWith("@") -> tokens += Token(false, it.removePrefix("@"), mutableListOf())
                it.startsWith("!@") -> tokens += Token(true, it.removePrefix("!@"), mutableListOf())
                else -> tokens.lastOrNull()?.body?.add(it)
            }
        }
        return tokens
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val expressions = List(64) { "@range $it !@self !@type ARMOR_STAND !@team" }
        for (text in expressions) {
            val expected = splitTokens(text).map { Triple(it.head, it.reverse, it.body) }
            check(expected == SelectorExpressions.parse(text).map { Triple(it.head, it.reverse, it.body) })
        }
        compare("parse", 100_000,
            { i -> splitTokens(expressions[i % 64]).first().body[0].length },
            { i -> SelectorExpressions.parse(expressions[i % 64]).first().body[0].length },
        )
        val random = Random(221)
        val samples = List(64) { List(256) { random.nextDouble(1024.0) } }
        fun baseline(i: Int) = samples[i % 64].asSequence().filter { it <= 768.0 }.sorted().take(3).toList()
        fun nearest(i: Int) = nearestWithin(samples[i % 64], 3, 768.0) { it }
        samples.indices.forEach { check(baseline(it) == nearest(it)) }
        compare("nearest", 10_000, { baseline(it).hashCode() }, { nearest(it).hashCode() })
    }

    private fun compare(label: String, count: Int, before: (Int) -> Int, after: (Int) -> Int) {
        fun sample(block: (Int) -> Int): Long {
            var checksum = 0
            val nanos = measureNanoTime { repeat(count) { checksum += block(it) } }
            sink = checksum
            return nanos / count
        }
        val old = mutableListOf<Long>()
        val new = mutableListOf<Long>()
        repeat(14) { index ->
            val first = sample(if (index % 2 == 0) before else after)
            val second = sample(if (index % 2 == 0) after else before)
            if (index >= 5) {
                old += if (index % 2 == 0) first else second
                new += if (index % 2 == 0) second else first
            }
        }
        println("$label median ns/op, before=${old.sorted()[4]}, after=${new.sorted()[4]}")
    }
}
