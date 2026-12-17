package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.LineStatus
import com.thangkieu.purrlook.core.Lta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class LtaTest {
    private val arrival = """
        {"odata.metadata":"https://datamall2.mytransport.sg/ltaodataservice/v3/BusArrival","BusStopCode":"28009",
         "Services":[
          {"ServiceNo":"78","Operator":"TTS",
           "NextBus":{"OriginCode":"28009","DestinationCode":"28009","EstimatedArrival":"2026-12-16T14:41:30+08:00","Monitored":1,"Load":"SEA","Feature":"WAB","Type":"DD"},
           "NextBus2":{"EstimatedArrival":"2026-12-16T14:48:10+08:00","Load":"SDA"},
           "NextBus3":{"EstimatedArrival":"","Load":""}},
          {"ServiceNo":"143M","Operator":"SBST","NextBus":{"EstimatedArrival":"2026-12-16T14:52:00+08:00","Load":"LSD"}},
          {"ServiceNo":"66","Operator":"SBST","NextBus":{"EstimatedArrival":"2026-12-16T14:43:00+08:00","Load":"SEA"},
           "NextBus2":{"EstimatedArrival":"2026-12-16T14:50:00+08:00"}}
         ]}
    """.trimIndent()

    @Test fun readsServicesInNumberOrder() {
        val services = Lta.parseBusArrival(arrival)
        assertEquals(listOf("66", "78", "143M"), services.map { it.no })
        val b78 = services[1]
        assertEquals(2, b78.arrivals.size)
        assertEquals(OffsetDateTime.parse("2026-12-16T14:41:30+08:00").toInstant().toEpochMilli(), b78.arrivals[0])
        assertEquals("SEA", b78.load)
    }

    @Test fun readsDoubleDeckForTheNextBus() {
        val services = Lta.parseBusArrival(arrival)
        val b78 = services.first { it.no == "78" }
        assertEquals(listOf("DD", ""), b78.types)
        assertEquals("DD", b78.nextType(b78.arrivals[0] - 120_000))
        // Once the double decker has gone, the next bus's type counts (LTA gave none here).
        assertEquals("", b78.nextType(b78.arrivals[0] + 90_000))
        assertEquals("", services.first { it.no == "66" }.nextType(0))
    }

    @Test fun emptyStopGivesNoServices() {
        assertTrue(Lta.parseBusArrival("""{"BusStopCode":"99999","Services":[]}""").isEmpty())
    }

    @Test fun readsBusStops() {
        val body = """{"value":[{"BusStopCode":"28009","RoadName":"Jurong East St 12","Description":"Jurong East Int","Latitude":1.333,"Longitude":103.741}]}"""
        val stops = Lta.parseBusStops(body)
        assertEquals("Jurong East Int", stops.single().name)
        assertEquals(103.741, stops.single().lon, 1e-9)
    }

    @Test fun normalServiceHasNoDisruption() {
        val s = Lta.parseAlerts("""{"value":{"Status":1,"AffectedSegments":[],"Message":[]}}""")
        assertFalse(s.disrupted)
        assertTrue(Lta.affects(s, listOf("EWL")).isEmpty())
    }

    @Test fun disruptionOnWatchedLine() {
        val body = """
            {"value":{"Status":2,
              "AffectedSegments":[{"Line":"NSL","Direction":"Jurong East","Stations":"NS1,NS2,NS3","FreePublicBus":"NS1,NS2,NS3","FreeMRTShuttle":"","MRTShuttleDirection":""}],
              "Message":[{"Content":"1710hrs: NSL - No train service between Jurong East and Choa Chu Kang.","CreatedDate":"2026-12-16 17:10:00"}]}}
        """.trimIndent()
        val s = Lta.parseAlerts(body)
        assertTrue(s.disrupted)
        assertEquals(listOf("NSL"), s.lines)
        assertTrue(s.message.startsWith("1710hrs"))
        assertEquals(listOf("NSL"), Lta.affects(s, listOf("EWL", "NSL")))
        assertTrue(Lta.affects(s, listOf("EWL")).isEmpty())
    }

    @Test fun olderListShapeAndBranchLines() {
        val s = Lta.parseAlerts("""{"value":[{"Status":2,"AffectedSegments":[{"Line":"CGL"}],"Message":[]}]}""")
        assertEquals(listOf("EWL"), Lta.affects(s, listOf("EWL")))
    }

    @Test fun disruptionWithoutLinesCountsForAll() {
        assertEquals(listOf("DTL"), Lta.affects(LineStatus(true), listOf("DTL")))
    }
}
