package projekt.tf2liveticker

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import projekt.tf2liveticker.api_callers.RetrofitEtf2lInstance
import projekt.tf2liveticker.api_callers.RetrofitLogInstance
import projekt.tf2liveticker.helper_classes.CalendarHelper
import projekt.tf2liveticker.helper_classes.GameMode
import projekt.tf2liveticker.helper_classes.LogResponse
import projekt.tf2liveticker.helper_classes.MapData
import projekt.tf2liveticker.helper_classes.Match
import projekt.tf2liveticker.helper_classes.MatchState
import projekt.tf2liveticker.helper_classes.MilliSecondConverter
import projekt.tf2liveticker.helper_classes.NotificationHelper
import projekt.tf2liveticker.helper_classes.Player
import projekt.tf2liveticker.helper_classes.PlayerLog
import projekt.tf2liveticker.helper_classes.RecentLogResponse
import projekt.tf2liveticker.helper_classes.TeamData
import kotlin.random.Random

@Serializable
class MatchData(
    var match: Match,
    var bestOf: Int = match.maps.size,
    var mapsNeededToWin: Int = (bestOf / 2) + 1,
    var team1score: Int = 0,
    var team2score: Int = 0,
    val team1data: TeamData = TeamData(id = match.clan1.id),
    val team2data: TeamData = TeamData(id = match.clan2.id),
    var selected: Boolean = false,
    var dateString: String = "",
    var mapTiesAllowed: Boolean = (bestOf % 2 == 0),
    var matchTiesAllowed: Boolean = true,
    var mapEndedReason: String = "",
    var mapsPlayed: Int = 0,
    var matchState: MatchState = MatchState.WAITING,
    val kothScoreLimit: Int = 3,
    var participatingPlayers: ArrayList<PlayerLog> = ArrayList<PlayerLog>()
) {
    var observableSelected by mutableStateOf(false)
    var mutableMapDataList = mutableListOf<MapData>()

    fun matchOnGoing(): Boolean {
        return (System.currentTimeMillis() > match.time * 1000) &&
                (System.currentTimeMillis() - match.time * 1000 < MilliSecondConverter.HOURS_3) &&
                (matchState != MatchState.ENDED && matchState != MatchState.CANCELLED)
    }

    fun logIDNotInUse(LogID: Int): Boolean {
        if (mutableMapDataList.isEmpty()) {
            return true
        } else {
            for (map in mutableMapDataList) {
                if (map.logID == LogID) {
                    return false
                }
            }
            return true
        }
    }

    fun getDateStringFormatted(): String {
        if (this.dateString == "") {
            this.dateString = CalendarHelper().buildDateStringDDMMYY(match.time)
        }
        return this.dateString
    }

    fun getLatestMap(): MapData {
        if (mutableMapDataList.isEmpty()) {
            mutableMapDataList.add(MapData())
            return mutableMapDataList.first()
        } else {
            return mutableMapDataList.last()
        }
    }

    fun mapInfoStringBuilder(mapData: MapData = getLatestMap()) {
        if (mapData.logID == 0) {
            mapData.infoString = ""
        } else {
            val minutes = if (mapData.length / 60 < 10) {
                "0"
            } else {
                ""
            } + mapData.length / 60
            val seconds = if (mapData.length % 60 < 10) {
                "0"
            } else {
                ""
            } + mapData.length % 60 //arrrrrgh

            val isLeading = if (mapData.mapEnded) {
                " won "
            } else {
                " is leading "
            }

            val mapScore =
                (if (mapData.blueScore > mapData.redScore) {
                    if (mapData.blueTeamID == this.team1data.id) {
                        this.match.clan1.name
                    } else {
                        this.match.clan2.name
                    } + isLeading + mapData.blueScore.toString() + " - " + mapData.redScore
                } else if (mapData.blueScore < mapData.redScore) {
                    if (mapData.redTeamID == this.team1data.id) {
                        this.match.clan1.name
                    } else {
                        this.match.clan2.name
                    } + isLeading + mapData.redScore.toString() + " - " + mapData.blueScore
                } else {
                    "tied " + mapData.blueScore.toString() + " - " + mapData.redScore
                })
            val mapInfo = " on " + mapData.name + " after " + minutes + ":" + seconds

            mapData.infoString = "$mapScore$mapInfo" + if (mapData.mapEnded) {
                "\n"
            } else {
                ""
            }
        }
    }


    fun matchInfoStringBuilder(): String {
        var matchInfo = ""
        if (matchState == MatchState.CANCELLED) {
            matchInfo = "No log found 30 minutes after supposed match start."
        } else {
            mutableMapDataList.forEach {
                mapInfoStringBuilder(it)
                matchInfo = it.infoString + "\n" + matchInfo
            }
        }
        return matchInfo
    }

    suspend fun checkRecentLogs() {
        val randID = getRandomParticipant().steam?.id64
        val response = RetrofitLogInstance.log_api.getRecentLogs(randID)
        Log.d("checkRecentLogs", "${response.logs.first()}")
        if (response.logs.first().id > getLatestMap().logID) {
            getLatestMap().mapEnded = true
            this.mapEndedReason = "RecentLogFound"
        }
    }

    fun getPlayersFromLog(latest: LogResponse): List<Player> {
        val players = latest.players.map { (steam3Id, stats) ->

            Player(
                steam3Id = steam3Id,
                name = latest.names[steam3Id] ?: "Unknown",
                team = stats.team,
                kills = stats.kills,
                deaths = stats.deaths,
                assists = stats.assists,
                damage = stats.dmg
            )
        }
        return players
    }

    suspend fun searchLiveLog() {

        if (mutableMapDataList.last().logID == 0) {

            if (team1data.players.isEmpty() || team2data.players.isEmpty()) {
                getParticipantsAndTags()
            }

            val randomPlayerRequest = tryRandomCombination()

            if (randomPlayerRequest.logs.isNotEmpty()) {
                if (logIDNotInUse(randomPlayerRequest.logs.first().id)
                    && randomPlayerRequest.logs.first().date >= match.time) {
                    val latest =
                        RetrofitLogInstance.log_api.getResults(randomPlayerRequest.logs.first().id)

                    val players = getPlayersFromLog(latest)

                    if (isLiveLog(players)) {
                        mutableMapDataList.last().logID = randomPlayerRequest.logs[0].id
                        mutableMapDataList.last().name = randomPlayerRequest.logs[0].map
                    }
                }
            }
        }
    }

    suspend fun didMatchReschedule(): Boolean {
        val newTime = RetrofitEtf2lInstance.etf2l_api.getMatch(match.id).time
        if (newTime != match.time) {
            match.time = newTime
            return true
        }
        return false
    }


    suspend fun getParticipantsAndTags() {

        val team1 = RetrofitEtf2lInstance.etf2l_api.getTeam(id = match.clan1.id)
        team1data.players = team1.team.players
        val team2 = RetrofitEtf2lInstance.etf2l_api.getTeam(id = match.clan2.id)
        team2data.players = team2.team.players

    }

    suspend fun tryRandomCombination(): RecentLogResponse {
        val list = getPlayerCombinationFromTeams()
        Log.d("findLiveLog", "Spieler: ${list[0].name} ${list[0].steam?.id64}") //und ${list[1].name}")
        return RetrofitLogInstance.log_api.getRecentLogs(list[0].steam?.id64) //+ "," + list[1].steam?.id64)
    }

    fun isLiveLog(players: List<Player>): Boolean {
        var relevantPlayerCounter = 0
        players.forEach { player -> //extrahieren!!
            val id = player.steam3Id

            team1data.players.forEach { //später ändern!!!!
                val steam = it.steam
                val s64 = steam?.id64
                val steam3 = s64?.toLong()
                if ("[U:1:${steam3?.minus(76561197960265728)}]" == id) {     //it.steam?.id3 == id) {
                    if (player.team == "Red") { //case sensitive..
                        mutableMapDataList.last().redTeamID =
                            team1data.id
                        mutableMapDataList.last().blueTeamID =
                            team2data.id
                    }
                    relevantPlayerCounter++
                    participatingPlayers.add(it)
                }
            }

            team2data.players.forEach {
                if ("[U:1:${
                        it.steam?.id64?.toLong()?.minus(76561197960265728)
                    }]" == id
                ) { //it.steam?.id3 == id) {
                    if (player.team == "Red") {
                        mutableMapDataList.last().redTeamID =
                            team2data.id
                        mutableMapDataList.last().blueTeamID =
                            team1data.id
                    }
                    relevantPlayerCounter++
                    participatingPlayers.add(it)
                }
            }
        }
        return (relevantPlayerCounter >= 8 ||
                relevantPlayerCounter == (team2data.players.size + team1data.players.size)
                )
    }

    suspend fun updateMapScore(context: Context) {

        val latestMap = getLatestMap()

        val response = RetrofitLogInstance.log_api.getResults(latestMap.logID)

        latestMap.updated = false
        latestMap.lastUpdated = response.info.date * 1000

        if (latestMap.length != response.length) {
            latestMap.updated = true

            if (response.teams["Red"]?.score!! + response.teams["Blue"]?.score!! == latestMap.redScore + latestMap.blueScore
                && response.rounds.last().winner != null
            ) {
                latestMap.mapEnded = true
                this.mapEndedReason = "LogUpdateWithoutScoreChangeOrRoundReset"
            }
        }
        //
        latestMap.length = response.length
        latestMap.redScore = response.teams["Red"]?.score!!
        latestMap.blueScore = response.teams["Blue"]?.score!!

        if (latestMap.updated) {
            buildNotification(context)
        }
        if (latestMap.gameMode == GameMode.NONE) {
            latestMap.setGameMode()
        }
        if ((latestMap.redScore == 5 || latestMap.blueScore == 5) ||
            (latestMap.gameMode == GameMode.KOTH
                    && (latestMap.redScore == kothScoreLimit || latestMap.blueScore == kothScoreLimit))
        ) {
            latestMap.mapEnded = true
            this.mapEndedReason = "ScoreLimitReached"
        }

        if (System.currentTimeMillis() - latestMap.lastUpdated > MilliSecondConverter.MINUTES_05) {
            checkRecentLogs()
        }

        if (System.currentTimeMillis() - latestMap.lastUpdated > MilliSecondConverter.MINUTES_30) {
            latestMap.mapEnded = true
            this.mapEndedReason = "TimeoutReached"
        }

        if (latestMap.mapEnded) {
            if (!latestMap.mapConsidered) {
                latestMap.mapConsidered = true
                mapsPlayed++
                updateMatchScore(latestMap, context)
            }
        }
    }


    fun buildNotification(context: Context) {
        NotificationHelper.showMatchNotification(
            context = context,
            title = if (matchState == MatchState.ENDED) {
                "${match.clan1.name} $team1score - $team2score ${match.clan2.name} concluded!"
            } else {
                "${match.clan1.name} $team1score - $team2score ${match.clan2.name}"
            },
            message = matchInfoStringBuilder(),
            notificationId = match.id,
            onGoing = (matchState == MatchState.STARTED)
        )
    }

    fun updateTeamForColor(color: String, mapData: MapData) {
        if (color == "red") {
            if (this.team1data.id == mapData.redTeamID) {
                this.team1score++
                mapData.winner = this.match.clan1.name
            } else {
                this.team2score++
                mapData.winner = this.match.clan2.name
            }
        } else {
            if (this.team1data.id == mapData.blueTeamID) {
                this.team1score++
                mapData.winner = this.match.clan1.name
            } else {
                this.team2score++
                mapData.winner = this.match.clan1.name
            }
        }
    }

    fun updateMatchScore(mapData: MapData, context: Context) {

        if (mapData.redScore == mapData.blueScore) {
            mapData.winner = "tie"
            if (this.mapTiesAllowed) {
                team1score++
                team2score++
            }
        } else if (mapData.redScore > mapData.blueScore) {
            updateTeamForColor("red", mapData)
        } else {
            updateTeamForColor("blue", mapData)
        }
        if (team1score == mapsNeededToWin
            || team2score == mapsNeededToWin
        ) {
            matchState = MatchState.ENDED
        }

        if (this.matchTiesAllowed && mapsPlayed == bestOf) {
            matchState = MatchState.ENDED
        }

        buildNotification(context)

        if (matchState != MatchState.ENDED || matchState != MatchState.CANCELLED) {
            mutableMapDataList.add(MapData())
        }

    }

    fun getRandomParticipant(): PlayerLog {
        return participatingPlayers[Random.nextInt(participatingPlayers.size - 1)]
    }

    fun getPlayerCombinationFromTeams(): List<PlayerLog> {
        Log.d("getPlayerCombination", "team 1: ${team1data.players}")
        Log.d("getPlayerCombination", "team 2: ${team2data.players}")
        if (team1data.players.size == 1 && team2data.players.size == 1) { //testing purposes :DDD
            return listOf(
                team1data.players[0],
                team2data.players[0]
            )
        } else {
            return listOf(
                team1data.players[Random.nextInt(team1data.players.size - 1)],
                team2data.players[Random.nextInt(team2data.players.size - 1)]
            )
        }

    }

    fun containsFilter(filter: String): Boolean {
        return ((match.clan1.name + match.clan2.name
                + match.competition
                + match.division
                ).uppercase()
            .contains(filter.uppercase())
                )
    }
}