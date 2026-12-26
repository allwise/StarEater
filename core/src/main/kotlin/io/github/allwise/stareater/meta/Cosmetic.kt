package io.github.allwise.stareater.meta

import io.github.allwise.stareater.sim.GameMode

/** The things about the o that can be dressed up. One of each is worn at a time. */
enum class Slot(val title: String, val one: String) {
    COLOUR("COLOURS", "COLOUR"),
    TRAIL("TRAILS", "TRAIL"),
    HAT("HATS", "HAT"),
    SYMBOL("SYMBOLS", "SYMBOL"),

    /** What goes off when a level is cleared, or when the o is eaten. */
    CELEBRATION("CELEBRATE", "CELEBRATION"),
}

/**
 * A feat of skill worth a skin, seen at the moment it is done ([Profile.did]). Saves hold these by name.
 */
enum class Feat {
    /** The top of the ordinary combo, x9, held for [Profile.FEAT_HOLD] seconds without a break. (It used to be enough to reach it.) */
    TOP_COMBO,

    /** Level (or wave) 10 of Matrix, Flow or Endless without using a pocket item. */
    PURE_TEN,

    /** A boss beaten without taking a hit, shields and Second Wind included. */
    UNTOUCHED_BOSS,

    /** The whole campaign, level 1 to 30, in one run. */
    ONE_RUN,
}

/** Something you have to do rather than buy. [short] fits on a shop card (20 characters), [long] in the panel beside it. */
class Goal(val short: String, val long: String, val done: (Profile) -> Boolean)

private fun campaign(boss: Int) = Goal("CAMPAIGN LEVEL $boss", "Beat the boss on level $boss of the campaign.") { it.checkpoint >= boss }

private fun reach(mode: GameMode, name: String, level: Int, unit: String = "LEVEL") =
    Goal("$name $unit $level", "Reach ${unit.lowercase()} $level in ${mode.title}.") { it.bestIn(mode) >= level }

private fun feat(f: Feat, short: String, long: String) = Goal(short, long) { it.hasDone(f) }

/**
 * Everything in the skin shop. Looks only: nothing here may ever change how the game plays.
 *
 * The first of each [Slot] is the plain look, always owned: wearing it is how that slot is switched
 * off. The rest either have a [price] in stardust or a [goal] to reach, never both. One with a [season]
 * is only sold in it. How each one is
 * drawn is `gfx/PlayerArt`'s business.
 *
 * Saves hold these by constant name, so rename the title, not the constant.
 */
enum class Cosmetic(val slot: Slot, val title: String, val blurb: String, val price: Int = 0, val goal: Goal? = null, val season: Season? = null) {
    CLASSIC(Slot.COLOUR, "CLASSIC", "Starlight white. Goes with everything."),
    ICE(Slot.COLOUR, "ICE", "Cool under pressure.", goal = campaign(10)),
    AMETHYST(Slot.COLOUR, "AMETHYST", "Twenty levels of pressure makes a gem.", goal = campaign(20)),
    SUPERNOVA(Slot.COLOUR, "SUPERNOVA", "Every colour at once. You earned it.", goal = campaign(30)),
    PHOSPHOR(Slot.COLOUR, "PHOSPHOR", "There is no spoon. There is an o.", goal = reach(GameMode.MATRIX, "MATRIX", 10)),
    ROSE(Slot.COLOUR, "ROSE", "Smells like stardust.", 350),
    MINT(Slot.COLOUR, "MINT", "Fresh. The letters will not notice.", 350),
    PEACH(Slot.COLOUR, "PEACH", "Soft, round and hard to catch.", 350),
    CHROME(Slot.COLOUR, "CHROME", "Polished till it shimmers.", 750),
    AURORA(Slot.COLOUR, "AURORA", "Northern lights, travel size.", 1200),
    GILDED(Slot.COLOUR, "GILDED", "Subtle? No. Shiny? Very.", 1800),

    NO_TRAIL(Slot.TRAIL, "EXHAUST", "The plain old puff."),
    STARDUST(Slot.TRAIL, "GLITTER", "You will never get it out of the carpet.", 440),
    EMBERS(Slot.TRAIL, "EMBERS", "Running a bit hot.", 525),
    BUBBLES(Slot.TRAIL, "BUBBLES", "In space, no one can hear you pop.", 525),
    COMET(Slot.TRAIL, "COMET TAIL", "A long, cool streak of light.", 900),
    RAINBOW(Slot.TRAIL, "RAINBOW", "All the way across the sky.", 1500),
    SLIPSTREAM(Slot.TRAIL, "SLIPSTREAM", "Go with it.", goal = reach(GameMode.FLOW, "FLOW", 10)),
    HOT_STREAK(Slot.TRAIL, "HOT STREAK", "Still warm from the last nine.", goal = feat(Feat.TOP_COMBO, "HOLD x9 FOR 15 SEC", "Keep a x9 combo going for 15 seconds in one level, any mode.")),

    NO_HAT(Slot.HAT, "NO HAT", "Bare and aerodynamic."),
    PARTY_HAT(Slot.HAT, "PARTY HAT", "Every star is a celebration.", 350),
    ANTENNAE(Slot.HAT, "ANTENNAE", "Reception is excellent up here.", 440),
    TOP_HAT(Slot.HAT, "TOP HAT", "Being eaten is no excuse to look shabby.", 525),
    VIKING(Slot.HAT, "VIKING HELMET", "Not historically accurate. Very fierce.", 675),
    CROWN(Slot.HAT, "CROWN", "It does nothing. It costs a fortune.", 3000),
    HALO(Slot.HAT, "HALO", "For patience beyond the call.", goal = reach(GameMode.ENDLESS, "ENDLESS", 10, "WAVE")),
    PROPELLER(Slot.HAT, "PROPELLER CAP", "For showing up.", goal = Goal("7 DAILY RUN DAYS", "Score in the daily run on seven different days.") { it.dailyHistory().size >= 7 }),
    GRADUATE(Slot.HAT, "MORTARBOARD", "Doctor of Eating Things.", goal = Goal("FULL SKILL TREE", "Buy every skill in the skill tree.") { it.mastered }),
    HORNS(Slot.HAT, "HORNS", "The boss never laid a serif on you.", goal = feat(Feat.UNTOUCHED_BOSS, "UNTOUCHED BOSS", "Beat any boss without taking a hit. A hit on a shield counts.")),
    LAUREL(Slot.HAT, "LAUREL", "Now do not rest on it.", goal = feat(Feat.ONE_RUN, "1 TO 30 IN ONE RUN", "Win the campaign in one run, from level 1.")),
    NISSE(Slot.HAT, "NISSE HAT", "Leave out porridge. You have been warned.", 440, season = Season.CHRISTMAS),
    BUNNY(Slot.HAT, "BUNNY EARS", "Hop, one tile at a time.", 440, season = Season.EASTER),
    RUSS(Slot.HAT, "RUSS CAP", "Three weeks without sleep. Worth it.", 525, season = Season.RUSS),
    FLOWERS(Slot.HAT, "FLOWER CROWN", "Seven kinds, picked in silence.", 525, season = Season.MIDSUMMER),
    WITCH(Slot.HAT, "WITCH HAT", "Boo.", 525, season = Season.HALLOWEEN),

    THE_O(Slot.SYMBOL, "THE o", "The original."),
    SQUARE(Slot.SYMBOL, "SQUARE", "An o with corners. Cuts them, too.", 350),
    QUESTION(Slot.SYMBOL, "WHAT?", "Even you are not sure.", 440),
    ROGUE(Slot.SYMBOL, "ROGUE @", "Older players will nod at you.", 525),
    SMILEY(Slot.SYMBOL, "SMILEY", "Looks where it is going. Do you?", 600),
    HEART(Slot.SYMBOL, "HEART", "The letters love you. With ketchup.", 750),
    SATURN(Slot.SYMBOL, "SATURN", "You liked it, so you put a ring on it.", 1200),
    DIAMOND(Slot.SYMBOL, "DIAMOND", "Pure. Like the run that got it.", goal = feat(Feat.PURE_TEN, "PURE TO LEVEL 10", "Reach level 10 in Matrix, Flow or Endless without using a pocket item.")),

    NO_FUSS(Slot.CELEBRATION, "NO FUSS", "Win some, get eaten by some."),
    CONFETTI(Slot.CELEBRATION, "CONFETTI", "Somebody has to sweep this up.", 1500),
    BALLOONS(Slot.CELEBRATION, "BALLOONS", "Up, up and eaten.", 1950),
    DISCO(Slot.CELEBRATION, "DISCO", "Go out dancing.", 2700),
    BIG_BANG(Slot.CELEBRATION, "BIG BANG", "Starts a new universe. Small one.", 3750);

    /** The plain look of its slot: owned from the start, worn when nothing else is. */
    val plain: Boolean get() = price == 0 && goal == null

    companion object {
        fun of(slot: Slot): List<Cosmetic> = values().filter { it.slot == slot }
        fun plain(slot: Slot): Cosmetic = values().first { it.slot == slot }
    }
}

/** What the o is wearing: one [Cosmetic] a slot. */
class Look(private val worn: Map<Slot, Cosmetic> = emptyMap()) {
    operator fun get(slot: Slot): Cosmetic = worn[slot] ?: Cosmetic.plain(slot)

    /** The same, with [c] on instead of whatever was in its slot. */
    fun with(c: Cosmetic): Look = Look(worn + (c.slot to c))
}
