package com.mg4.arcade

import android.graphics.Color
import kotlin.math.abs

private const val W = ArcadeView.W

private fun record(p: Profile) = if (p.played == 0) "No matches yet" else "${p.wins} won of ${p.played}"

/** The page before a Tanks match: who's playing, in which tank, against whom. */
class TanksSetupScreen(app: ArcadeView) : Screen(app) {
    private val family = app.store.family
    private val saved = app.store.get(Game.TANKS.key)?.takeIf { canResume(Game.TANKS, it.game) }

    private fun start(level: Level) = app.show(TanksScreen(app, Tanks(), level))

    override fun draw(ui: Ui) {
        ui.button("back", 40f, 26f, 180f, 96f, "Back") { back() }
        ui.text("Tanks", W / 2, 76f, 58f)
        for (seat in 0..1) {
            val l = if (seat == 0) W - 600 else 40f; val c = l + 280; val p = family.at(seat)
            ui.rect(l, 150f, l + 560, 690f, C.PANEL, 22f)
            ui.text(if (seat == 0) "Driver's side" else "Passenger's side", c, 190f, 28f, C.DIM, heavy = false)
            ui.rect(l + 60, 420f, l + 500, 434f, C.GO, 6f)
            drawTank(ui, c, 420f, if (seat == 0) 145f else 35f, p.look, 4.6f)
            ui.text(p.name, c, 480f, 54f, p.colour.rgb, max = 500f)
            ui.text(record(p), c, 530f, 26f, C.DIM, heavy = false)
            ui.button("who$seat", l + 24, 570f, 250f, 100f, "Change player", size = 28f) { app.show(PlayersScreen(app, seat) { TanksSetupScreen(app) }) }
            ui.button("tank$seat", l + 286, 570f, 250f, 100f, "Edit tank", size = 28f) { app.show(EditScreen(app, p) { TanksSetupScreen(app) }) }
        }
        val l = 640f; val w = 640f; val me = family.at(0).name
        val top = if (saved != null) 325f else 230f
        if (saved != null) ui.button("resume", l, 150f, w, 115f, "Carry on", C.GO, 42f,
            sub = if (saved.level == Level.HUMAN) "${saved.name(1, family)} v ${saved.name(0, family)}" else "${saved.name(0, family)} v the car, ${saved.level.label.lowercase()}") {
            saved.reseat(family); app.show(TanksScreen(app, Tanks.decode(saved.game)!!, saved.level))
        }
        ui.text("2 players", W / 2, top - 25, 30f, C.DIM, heavy = false)
        ui.button("p2", l, top, w, 125f, "${family.at(1).name} v $me", Color.rgb(38, 104, 178), 44f, sub = "Take turns on this screen") { start(Level.HUMAN) }
        ui.text("$me v the car", W / 2, top + 185, 30f, C.DIM, heavy = false, max = w)
        listOf(Level.EASY, Level.MEDIUM, Level.HARD).forEachIndexed { i, v ->
            ui.button(v.name, l + i * 217, top + 215, 206f, 125f, v.label, Color.rgb(166, 98, 38), 36f) { start(v) }
        }
    }
}

/** Everyone's profiles. Tap one to put that person in the chosen seat. */
class PlayersScreen(app: ArcadeView, private var seat: Int, private val then: () -> Screen) : Screen(app) {
    private val family = app.store.family
    override fun back() = app.show(then())
    private fun edit(p: Profile) = app.show(EditScreen(app, p) { PlayersScreen(app, seat, then) })

    override fun draw(ui: Ui) {
        ui.button("back", 40f, 26f, 180f, 96f, "Done", C.GO) { back() }
        for (s in 0..1) ui.button("seat$s", if (s == 1) 260f else 920f, 26f, 620f, 96f, family.at(s).name, size = 34f,
            sub = if (s == 0) "Driver's side" else "Passenger's side", selected = seat == s) { seat = s }
        ui.button("add", W - 340, 26f, 300f, 96f, if (family.people.size < Family.MAX) "New player" else "Full", size = 30f, enabled = family.people.size < Family.MAX) {
            family.add()?.let { family.seat(seat, it.id); app.store.saveFamily(); edit(it); app.askName(it) }
        }
        family.people.forEachIndexed { i, p ->
            val l = 40f + i % 4 * 465; val t = 150f + i / 4 * 275
            ui.button("p${p.id}", l, t, 445f, 260f, "", C.PANEL, selected = family.at(seat) === p) { family.seat(seat, p.id); app.store.saveFamily() }
            drawTank(ui, l + 125, t + 145, 40f, p.look, 2.7f)
            for (s in 0..1) if (family.at(s) === p) ui.text(if (s == 0) "Driver's side" else "Passenger's side", l + 330, t + 45, 24f, C.GOLD, heavy = false)
            ui.button("edit${p.id}", l + 265, t + 78, 160f, 88f, "Edit", size = 28f) { edit(p) }
            ui.text(p.name, l + 24, t + 195, 38f, p.colour.rgb, android.graphics.Paint.Align.LEFT, max = 395f)
            ui.text(record(p), l + 24, t + 229, 22f, C.DIM, android.graphics.Paint.Align.LEFT, heavy = false)
        }
    }
}

/** One person's name, tank and settings. Every change is saved straight away. */
class EditScreen(app: ArcadeView, private val p: Profile, private val then: () -> Screen) : Screen(app) {
    private val family = app.store.family
    private var sure = false
    /** A pretend shot over the big tank, to show off the trail. */
    private val arc = Flight().apply { for (n in 0..60) add(170f + n * 5f, 330f - 130f * (1 - (n - 30) * (n - 30) / 900f)) }

    override fun back() = app.show(then())
    private fun change(edit: () -> Unit) { edit(); sure = false; app.store.saveFamily() }

    override fun draw(ui: Ui) {
        ui.button("back", 40f, 26f, 180f, 96f, "Done", C.GO) { back() }
        ui.button("name", W / 2 - 330, 26f, 660f, 96f, p.name, size = 42f, sub = "Tap to change the name") { sure = false; app.askName(p) }
        ui.button("delete", W - 340, 26f, 300f, 96f, if (sure) "Tap again to delete" else "Delete player", if (sure) C.STOP else C.KEY, 26f, enabled = family.canRemove) {
            if (!sure) sure = true else { family.remove(p.id); app.store.saveFamily(); back() }
        }

        ui.rect(40f, 150f, 600f, 690f, C.PANEL, 22f)
        drawTrail(ui, arc, p.trail, p.colour.rgb)
        ui.rect(90f, 560f, 550f, 576f, C.GO, 6f)
        drawTank(ui, 320f, 560f, 40f, p.look, 5.6f)
        ui.text("All tanks play the same", 320f, 640f, 26f, C.DIM, heavy = false)

        var row = 0
        fun <T> pick(title: String, all: List<T>, now: T, set: (T) -> Unit, label: (T) -> String, color: (T) -> Int = { C.KEY }, art: ((T, Float, Float) -> Unit)? = null) {
            val t = 150f + row * 109; val w = (1090f - (all.size - 1) * 10) / all.size
            ui.text(title, 640f, t + 48, 30f, C.DIM, android.graphics.Paint.Align.LEFT, heavy = false)
            all.forEachIndexed { i, v ->
                val l = 790f + i * (w + 10)
                ui.button("$title$i", l, t, w, 100f, if (art == null) label(v) else "", color(v), if (w < 130) 21f else 28f, selected = v == now) { change { set(v) } }
                if (art != null) { art(v, l + w / 2, t + 64); ui.text(label(v), l + w / 2, t + 79, 20f, heavy = false) }
            }
            row++
        }
        val c = p.colour.rgb
        pick("Tank", Style.values().toList(), p.style, { p.style = it }, { it.label }, art = { v, x, y -> drawTank(ui, x, y, 30f, Look(v, c), 1.45f) })
        pick("Colour", Colour.values().toList(), p.colour, { p.colour = it }, { it.label }, { it.rgb })
        pick("Pattern", Pattern.values().toList(), p.pattern, { p.pattern = it }, { it.label }, art = { v, x, y -> drawTank(ui, x, y, 30f, Look(p.style, c, v), 1.45f) })
        pick("Trail", Trail.values().toList(), p.trail, { p.trail = it }, { it.label }, art = { v, x, y ->
            drawTrail(ui, Flight().apply { for (n in 0..22) add(x - 95 + n * 8.6f, y - 24 + abs(n - 11) * 1.4f) }, v, c)
        })
        pick("Aim guide", listOf(false, true), p.longAim, { p.longAim = it }, { if (it) "Long, easier" else "Short" })
    }
}
