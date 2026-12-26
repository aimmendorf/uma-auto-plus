package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.GrandConcertFanPressure.RaceRow
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.utils.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GrandmastersFanRouteTest {
    private val six = List(6){ GoddessColor.RED } + listOf(null,null)
    private val today = GrandmastersPolicyContext(turn=14,rawSlots=six,slotsObserved=true)
    private val facts = GrandConcertCharacterFanFacts(listOf(GrandConcertFanGoal(30,5000)),emptyList())
    private val junior = RaceRow(RaceGrade.G3,3200,Aptitude.A)
    private val later = RaceRow(RaceGrade.G2,5400,Aptitude.A)
    private val calendar = (14..23).associateWith { listOf(junior) } + mapOf(29 to listOf(later))
    @Test fun slackAndTiming() {
        for (t in 14..17) {
            val route = GrandmastersFanRoute.afterTraining(today.copy(turn=t),1172,facts,calendar)!!
            println("T$t $route")
            assertFalse(Racing.forcesFanRace(true,route.defer))
        }
        fun ctx(double: Boolean) = today.copy(nonTrainingFragments=mapOf(GrandmastersActivityKind.RACE to FragmentRead(GoddessColor.BLUE,null,double)))
        fun defer(c: GrandmastersPolicyContext, fans: Int = 1172) = GrandmastersFanRoute.afterTraining(c,fans,facts,calendar)!!.defer
        assertTrue(defer(ctx(false)))
        assertFalse(defer(ctx(true)))
        assertTrue(defer(ctx(true).copy(slotsObserved=false)))
        assertTrue(defer(ctx(true).copy(wisdomReady=true)))
        assertTrue(defer(ctx(true).copy(rawSlots=List(8){GoddessColor.RED})))
        assertTrue(defer(ctx(true),5000))
        assertFalse(defer(ctx(false).copy(turn=29),3650))
    }
    @Test fun entryIsNotPayoutAndLostTurnReplans() {
        val rows = (25..29).associateWith { listOf(later) }
        fun route(day: Int, fans: Int) = GrandmastersFanRoute.afterTraining(today.copy(turn=day), fans,facts,rows)!!
        assertEquals(2000,route(25,1999).needed)
        assertFalse(route(25,1999).defer)
        assertTrue(route(25,2000).defer)
        // On day 28 only day 29 remains (1 race left), so protected requires already holding the full goal.
        assertFalse(route(28,4999).defer)
        assertTrue(route(28,5000).defer)
        for (t in listOf(24,37,48,61,72)) {
            val only = mapOf(t to listOf(junior))
            val f = GrandConcertCharacterFanFacts(listOf(GrandConcertFanGoal(t+1,5000)),emptyList())
            assertEquals(5000,GrandmastersFanRoute.afterTraining(today,4500,f,only)!!.needed)
        }
        assertNull(GrandmastersFanRoute.afterTraining(today,0,facts,rows))
    }

    @Test fun zennoDefersEarlyJuniorOpEvenWithRaceDoubleAndTakesSingleShotKyotoJuniorStakes() {
        val zennoFacts = GrandConcertCharacterFanFacts(listOf(GrandConcertFanGoal(28, 5000)), emptyList())
        val zennoCal =
            mapOf(
                18 to listOf(RaceRow(RaceGrade.OP, 1600, Aptitude.A)), // Fuyo Stakes
                22 to listOf(RaceRow(RaceGrade.G3, 3300, Aptitude.A)), // Kyoto Junior Stakes (single-shot with debut bonus)
                25 to listOf(RaceRow(RaceGrade.G3, 3800, Aptitude.A)), // Keisei Hai (full backup)
                26 to listOf(RaceRow(RaceGrade.OP, 2000, Aptitude.A)), // Wakagoma Stakes
                27 to listOf(RaceRow(RaceGrade.OP, 2000, Aptitude.A)), // Sumire Stakes
            )
        val t18Plain = today.copy(turn = 18)
        val t18Double = today.copy(turn = 18, nonTrainingFragments = mapOf(GrandmastersActivityKind.RACE to FragmentRead(GoddessColor.YELLOW, null, true)))
        val r18Plain = GrandmastersFanRoute.afterTraining(t18Plain, 1129, zennoFacts, zennoCal, debut = 1128)!!
        val r18Double = GrandmastersFanRoute.afterTraining(t18Double, 1129, zennoFacts, zennoCal, debut = 1128)!!
        // T18 Fuyo Stakes cannot clear 5000 alone, while T22 Kyoto Junior Stakes clears it in one shot: defer both x1 and x2.
        assertTrue(r18Plain.defer, "T18 should defer Fuyo Stakes: $r18Plain")
        assertTrue(r18Double.defer, "T18 x2 should still defer Fuyo Stakes instead of forcing two races: $r18Double")

        // At T22 (Kyoto Junior Stakes), racing clears 5000 in one shot (and deferring drops below T25 G3 1500-fan entry).
        val r22 = GrandmastersFanRoute.afterTraining(today.copy(turn = 22), 1129, zennoFacts, zennoCal, debut = 1128)!!
        assertFalse(r22.defer, "T22 Kyoto Junior Stakes should race once to clear 5000: $r22")
    }
    @Test fun mainPixels() {
        for (name in listOf("blue_active", "blue_learnable", "red_learnable", "yellow_learnable")) {
            val png = requireNotNull(javaClass.getResourceAsStream("/fixtures/grandmasters/insight_tree_$name.png")).use { FixturePng.read(it) }
            val live = SparkPixelSampler { x,y -> png.getRGB(x,y) }
            val masked = SparkPixelSampler { x,y -> if (y > 1700) 0 else png.getRGB(x,y) }
            assertEquals(name == "blue_active", grandmastersAbsorbDisabled(live,png.width,png.height),name)
            assertEquals(name != "blue_active", grandmastersInsightTreeLearnable(live,png.width,png.height),name)
            assertFalse(grandmastersAbsorbDisabled(masked,png.width,png.height))
        }
        fun read(name: String): Map<GrandmastersActivityKind,FragmentRead?> {
            val png = requireNotNull(javaClass.getResourceAsStream("/fixtures/grandmasters/$name.png")).use { FixturePng.read(it) }
            return readGrandmastersMainOffers(SparkPixelSampler { x,y -> png.getRGB(x,y) },png.width,png.height).also { println("$name $it") }
        }
        val paired=read("main_x2_badges")
        val held=read("main_gm_phase_5turns")
        val full=read("main_wisdom_ready_8slots")
        assertEquals(FragmentRead(GoddessColor.BLUE,null,true),paired[GrandmastersActivityKind.RACE])
        assertEquals(FragmentRead(GoddessColor.RED,null,true),paired[GrandmastersActivityKind.RECREATION])
        assertEquals(FragmentRead(GoddessColor.YELLOW,null,true),paired[GrandmastersActivityKind.REST])
        assertEquals(FragmentRead(GoddessColor.BLUE,null,false),held[GrandmastersActivityKind.RECREATION])
        assertNull(held[GrandmastersActivityKind.RACE])
        assertTrue(full.values.all { it == null })
    }
}
