package com.mg4.arcade

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    // ---- Park lock ----
    @Test fun lockOnlyOpensOnAFreshPark() {
        val l = ParkLock()
        assertEquals(Park.UNKNOWN, l.state(10_000))
        l.onRead(1, 10_000); assertEquals(Park.PARKED, l.state(10_500))
        for (g in 2..4) { l.onRead(g, 11_000); assertEquals(Park.NOT_PARKED, l.state(11_000)) }
        for (g in listOf(null, 0, 5, -1)) { l.onRead(g, 12_000); assertEquals(Park.UNKNOWN, l.state(12_000)) }
        l.onRead(1, 13_000); assertEquals("a stuck read must lock", Park.UNKNOWN, l.state(15_501))
        l.onRead(1, 16_000); l.reset(); assertEquals(Park.UNKNOWN, l.state(16_000))
    }

    // ---- Tic Tac Toe ----
    @Test fun ticTacToeWinDrawAndBlockedCells() {
        val g = TicTacToe(false)
        listOf(0, 3, 1, 4, 2).forEach { assertTrue(g.play(it)) }
        assertEquals(0, g.winner); assertFalse(g.play(8))
        val d = TicTacToe(false)
        listOf(0, 1, 2, 4, 3, 5, 7, 6, 8).forEach { assertTrue(d.play(it)) }
        assertTrue(d.isDraw); assertEquals(-1, d.winner)
        assertFalse(TicTacToe(false).apply { play(4) }.play(4))
    }

    @Test fun twistRemovesTheOldestPiece() {
        val g = TicTacToe(true)
        listOf(0, 1, 2, 4, 3, 5).forEach { assertTrue(g.play(it)) }
        assertEquals(0, g.leaving(0))
        assertFalse("can't replace a piece still on the board", g.canPlay(0))
        assertTrue(g.play(8))
        assertEquals(listOf(2, 3, 8), g.moves[0]); assertEquals(-1, g.owner(0))
    }

    private fun match(a: Level, b: Level, twist: Boolean, r: Random): Int {
        val g = TicTacToe(twist, r.nextInt(2))
        var n = 0
        while (!g.isOver && n++ < 80) assertTrue(g.play(g.think(if (g.turn == 0) a else b, r)))
        return g.winner
    }

    @Test fun hardTicTacToeNeverLosesClassic() {
        val r = Random(1)
        repeat(150) { assertNotEquals(1, match(Level.HARD, if (it % 2 == 0) Level.EASY else Level.MEDIUM, false, r)) }
        repeat(20) { assertEquals(-1, match(Level.HARD, Level.HARD, false, r)) }
    }

    @Test fun twistLevelsAreInOrder() {
        val r = Random(2)
        val w = (1..40).map { match(Level.HARD, Level.EASY, true, r) }
        println("twist hard v easy: ${w.groupingBy { it }.eachCount()}")
        assertTrue(w.count { it == 0 } > w.count { it == 1 } * 3)
    }

    // ---- Four in a Row ----
    @Test fun fourFindsEveryDirection() {
        fun play(vararg c: Int): FourInARow { val g = FourInARow(); c.forEach { assertTrue(g.play(it) >= 0) }; return g }
        assertEquals(0, play(0, 0, 1, 1, 2, 2, 3).winner)
        assertEquals(0, play(0, 1, 0, 1, 0, 1, 0).winner)
        assertEquals(0, play(0, 1, 1, 2, 2, 3, 2, 3, 3, 6, 3).winner)
        assertEquals(0, play(6, 5, 5, 4, 4, 3, 4, 3, 3, 0, 3).winner)
        assertEquals(4, play(0, 1, 0, 1, 0, 1, 0).win!!.size)
        val full = play(0, 0, 0, 0, 0, 0); assertEquals(-1, full.play(0))
    }

    private fun four(a: Level, b: Level, r: Random): Int {
        val g = FourInARow(r.nextInt(2))
        while (!g.isOver) assertTrue(g.play(g.think(if (g.turn == 0) a else b, r)) >= 0)
        return g.winner
    }

    @Test fun fourTakesWinsAndBlocks() {
        val g = FourInARow().apply { listOf(0, 6, 0, 6, 0).forEach { play(it) } }
        assertEquals(0, g.think(Level.HARD)); assertEquals(0, g.think(Level.MEDIUM))
        g.play(6 - 1); assertEquals(0, g.think(Level.MEDIUM))
    }

    @Test fun fourLevelsAreInOrder() {
        val r = Random(3)
        val he = (1..12).map { four(Level.HARD, Level.EASY, r) }.count { it == 0 }
        val hm = (1..12).map { four(Level.HARD, Level.MEDIUM, r) }
        println("four: hard beat easy $he/12, hard v medium ${hm.groupingBy { it }.eachCount()}")
        assertTrue(he >= 11); assertTrue(hm.count { it == 0 } > hm.count { it == 1 })
        val t = System.nanoTime(); FourInARow().think(Level.HARD); println("hard first move ${(System.nanoTime() - t) / 1_000_000} ms")
    }

    // ---- Tanks ----
    private fun Tanks.settle() { var n = 0; while (phase == Tanks.Phase.FLIGHT || phase == Tanks.Phase.SETTLE) { update(0.05f); check(n++ < 2000) { "shot never ended" } } }

    @Test fun everyWeaponFinishesAndKeepsGroundInRange() {
        repeat(150) { seed ->
            val g = Tanks(Random(seed)); val r = Random(seed)
            repeat(12) {
                if (g.phase != Tanks.Phase.AIM) g.advance()
                val w = Weapon.values().random(r)
                g.select(w); val chosen = g.current.weapon; val me = g.current; val before = me.ammo[chosen.ordinal]
                g.aim(r.nextInt(181), r.nextInt(10, 101)); g.fire()
                if (chosen != Weapon.SHELL) assertEquals(before - 1, me.ammo[chosen.ordinal])
                g.settle()
                assertTrue(g.ground.all { it in Tanks.TOP..Tanks.FLOOR })
                for (t in g.tanks) { assertEquals(g.ground[t.x], t.y, 0.01f); assertTrue(t.hp in 0..100) }
            }
        }
    }

    @Test fun craterDigsAndDirtBuilds() {
        for (w in listOf(Weapon.SHELL, Weapon.DIRT)) {
            var checked = 0
            repeat(20) { seed ->
                val g = Tanks(Random(seed)); val (x, y) = g.trace(100, 50) ?: return@repeat
                val before = g.ground[x.toInt()]
                if (y < before) return@repeat // burst against a tank, above the ground
                g.select(w); g.aim(100, 50); g.fire(); g.settle()
                val after = g.ground[x.toInt()]
                if (w == Weapon.SHELL && before < 550) { assertTrue(after > before + 20); checked++ }
                if (w == Weapon.DIRT && before > 250) { assertTrue(after < before - 20); checked++ }
            }
            assertTrue(checked > 5)
        }
    }

    private fun duel(a: Level, b: Level, seed: Int): Pair<Int, Int> {
        val g = Tanks(Random(seed)); var shots = 0
        while (g.phase != Tanks.Phase.MATCH_OVER) {
            if (g.phase == Tanks.Phase.ROUND_OVER) g.advance()
            val p = g.copy().plan(if (g.turn == 0) a else b)
            if (p.shield) g.raiseShield()
            g.select(p.weapon); g.aim(p.angle, p.power); g.fire(); g.settle()
            check(++shots < 400) { "match never ended" }
        }
        assertEquals(2, g.wins.max()); return (if (g.wins[0] == 2) 0 else 1) to shots
    }

    @Test fun tankLevelsAreInOrderAndMatchesEnd() {
        fun run(a: Level, b: Level): Int { val m = (1..30).map { duel(a, b, it) }
            println("tanks $a v $b: ${m.count { it.first == 0 }}/30, ${m.sumOf { it.second } / 30} shots a match"); return m.count { it.first == 0 } }
        assertTrue(run(Level.HARD, Level.EASY) >= 26)
        assertTrue(run(Level.HARD, Level.MEDIUM) >= 18)
        assertTrue(run(Level.MEDIUM, Level.EASY) >= 18)
    }

    @Test fun namesAreTidied() {
        assertEquals("Sam", cleanName("  Sam\n", "Blue"))
        assertEquals("Blue", cleanName("   ", "Blue")); assertEquals("", cleanName("", ""))
        assertEquals("Christophe", cleanName("Christopher|x", "Blue"))
    }

    @Test fun theDriverIsOnTheRight() {
        repeat(40) { seed -> val g = Tanks(Random(seed)); assertTrue(g.tanks[0].x > Tanks.W / 2 && g.tanks[1].x < Tanks.W / 2)
            assertTrue(g.tanks[0].angle > 90 && g.tanks[1].angle < 90) }
    }

    @Test fun anOlderSavedMatchIsTurnedRound() {
        val g = Tanks(Random(9)); g.aim(120, 70)
        val p = g.encode().split(';')
        // The same match as 1.1.0 kept it: player 0 on the left
        val h = p[0].split(',').toMutableList().also { it[2] = "${-g.wind}" }
        fun turned(t: String) = t.split(',').toMutableList().also { it[0] = "${Tanks.W - 1 - it[0].toInt()}"; it[2] = "${180 - it[2].toInt()}" }.joinToString(",")
        val old = listOf(h.joinToString(","), turned(p[1]), turned(p[2]), p[3].split(',').reversed().joinToString(",")).joinToString(";")
        assertNotEquals(g.encode(), old); assertEquals(g.encode(), Tanks.decode(old)!!.encode())
    }

    @Test fun drivingIsShortLimitedAndStaysOnTheGround() {
        repeat(60) { seed ->
            val g = Tanks(Random(seed)); val t = g.current; val way = if (seed % 2 == 0) -1 else 1
            var drives = 0
            repeat(6) {
                val x = t.x
                if (g.canDrive(way)) drives++
                g.drive(way)
                if (g.driving) { g.fire(); assertEquals("no firing on the move", Tanks.Phase.AIM, g.phase) }
                repeat(20) { g.update(0.05f) }
                assertFalse(g.driving); assertTrue((t.x - x) * way in 0..70)
                assertEquals(g.ground[t.x], t.y, 0.01f); assertTrue(t.x in 0 until Tanks.W)
            }
            assertTrue(drives <= Tank.MOVES); assertEquals(Tank.MOVES - drives, t.moves)
            assertEquals("still the same turn", 0, g.turn)
        }
    }

    @Test fun tanksCannotDrivePastEachOther() {
        repeat(20) { seed ->
            val g = Tanks(Random(seed)); g.ground.fill(500f); g.tanks.forEach { it.y = 500f }
            g.tanks[1].x = g.tanks[0].x - 150
            repeat(4) { g.drive(-1); repeat(20) { g.update(0.05f) } }
            assertEquals(100, g.tanks[0].x - g.tanks[1].x)
        }
    }

    @Test fun aShieldSoaksUpDamageOnce() {
        val g = Tanks(Random(1)); g.ground.fill(500f); g.tanks.forEach { it.y = 500f }
        g.raiseShield(); g.raiseShield()
        val me = g.current
        assertEquals(0, me.shields); assertEquals(Tank.SHIELD, me.shield)
        g.aim(90, 30); while (g.wind != 0 && g.trace(90, 30)!!.first.toInt() !in me.x - 60..me.x + 60) error("shot drifted")
        g.fire(); g.settle()
        assertTrue(me.shield < Tank.SHIELD); assertEquals(100, me.hp)
    }

    @Test fun matchesSavedBeforeTheFullScreenStillOpen() {
        val g = Tanks(Random(4)); val p = g.encode().split(';')
        // The same match as 1.2.0 kept it: 1778 wide, five weapons, no moves or shields
        fun old(t: String) = t.split(',').let { listOf("${it[0].toInt() - 71}") + it.subList(1, 5) + listOf("99", "1", "3", "0", "2") }.joinToString(",")
        val back = Tanks.decode(listOf(p[0], old(p[1]), old(p[2]), p[3].split(',').drop(71).dropLast(71).joinToString(",")).joinToString(";"))!!
        assertEquals(g.tanks.map { it.x }, back.tanks.map { it.x }); assertEquals(Tanks.W, back.ground.size)
        assertEquals(listOf(99, 1, 3, 0, 2, 2, 2, 1), back.current.ammo.toList()); assertEquals(Tank.MOVES, back.current.moves)
        assertEquals(back.encode(), Tanks.decode(back.encode())!!.encode())
    }

    // ---- Profiles ----
    @Test fun profilesComeBackTheSame() {
        val f = Family.fresh(listOf("Andrew", "Sam"))
        val p = f.add()!!.apply { name = "Mia, | ;"; style = Style.HOVER; pattern = Pattern.CAMO; trail = Trail.RAINBOW; longAim = true }
        assertFalse("a new player gets their own colour", p.colour in listOf(Colour.BLUE, Colour.ORANGE))
        f.seat(1, p.id); f.record(1, Level.HUMAN); f.record(0, Level.HARD)
        val b = Family.decode(f.encode())!!
        assertEquals(f.encode(), b.encode()); assertEquals("Mia, | ;", b.at(1).name); assertEquals(1, b.at(1).wins)
        assertEquals(2, b.at(0).played); assertEquals(1, b.at(0).wins)
        for (bad in listOf("", "x", "1,2", "1,2\njunk")) assertNull(Family.decode(bad))
    }

    @Test fun twoPeopleAlwaysHaveASeatEach() {
        val f = Family.fresh(listOf("A", "B"))
        f.seat(0, 2); assertEquals("B", f.at(0).name); assertEquals("they swap", "A", f.at(1).name)
        f.remove(1); assertEquals("never fewer than two", 2, f.people.size)
        while (f.add() != null) Unit
        assertEquals(Family.MAX, f.people.size)
        val r = Random(7)
        repeat(30) { if (r.nextBoolean()) f.remove(f.people.random(r).id) else { f.add(); f.seat(r.nextInt(2), f.people.random(r).id) }; assertTrue(f.at(0) !== f.at(1)) }
    }

    // ---- Saving ----
    @Test fun savesComeBackTheSame() {
        val t = TicTacToe(true).apply { listOf(0, 1, 2, 4, 3, 5, 8).forEach { play(it) } }
        assertEquals(t.encode(), TicTacToe.decode(t.encode())!!.encode())
        val f = FourInARow().apply { listOf(3, 3, 2, 1, 6).forEach { play(it) } }
        assertEquals(f.encode(), FourInARow.decode(f.encode())!!.encode())
        val g = Tanks(Random(5)); val start = g.encode()
        assertEquals(start, Tanks.decode(start)!!.encode())
        g.fire(); g.update(0.1f); assertEquals("mid-shot saves the turn start", start, g.encode())
        g.settle(); assertEquals(g.encode(), Tanks.decode(g.encode())!!.encode())
        for (bad in listOf("", "x", "1;2", "9;9;9;9", "0;0;1,1;2")) {
            assertNull(TicTacToe.decode(bad)); assertNull(FourInARow.decode(bad)); assertNull(Tanks.decode(bad))
        }
    }
}
