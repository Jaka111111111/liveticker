package projekt.tf2liveticker

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import projekt.tf2liveticker.alarm_manager.AlarmScheduler
import projekt.tf2liveticker.api_callers.RetrofitEtf2lInstance
import projekt.tf2liveticker.helper_classes.AppSettings
import projekt.tf2liveticker.helper_classes.Clan
import projekt.tf2liveticker.helper_classes.Competition
import projekt.tf2liveticker.helper_classes.Division
import projekt.tf2liveticker.helper_classes.Match
import projekt.tf2liveticker.helper_classes.MatchState
import projekt.tf2liveticker.helper_classes.MilliSecondConverter
import projekt.tf2liveticker.helper_classes.NotificationHelper
import projekt.tf2liveticker.helper_classes.PlayerLog
import projekt.tf2liveticker.helper_classes.PlayerSteam
import projekt.tf2liveticker.helper_classes.TeamData

class MatchRepository {

    var matchDataList: List<MatchData> = emptyList()
        private set

    var matches: List<Match> = emptyList()
        private set

    var appSettings: AppSettings = AppSettings()


    suspend fun refreshResultsDummy(context: Context, playerIDs: String) {
        val c1 = Clan("England", 0, "Placeholder")
        val c2 = Clan("England", 1, "Holdplacer")
        val com = Competition("Placeholder", 2, "Placeholder", "6v6")
        val d = Division(9, "hi", 1, 1)
        val ms = emptyList<String>()
        val players = playerIDs.split(",")
        var time = System.currentTimeMillis() / 1000

        if (players.size > 2) {
            time =
                    (players[2].toLong() * MilliSecondConverter.HOURS_1
                    + System.currentTimeMillis()
                    ) / 1000
        }
        var bestOf = 1
        if (players.size == 4) {
            bestOf = players[3].toInt()
        }

        val m = Match(
            matchDataList.size, c1, c2, com, d, ms, "1",
            time
        )
        val md = MatchData(m, mapsNeededToWin = (bestOf / 2) + 1, bestOf = bestOf, team1data = TeamData(
            id = 0,
            tag = ""
        ), team2data = TeamData(id = 1, tag = "")
        )
        md.selected = true
        md.team1data.players = mutableListOf<PlayerLog>(
            PlayerLog(
                "",
                0,
                "",
                "",
                PlayerSteam("", "", "", players[0]),
                ""
            )
        )
        md.team2data.players = mutableListOf<PlayerLog>(
            PlayerLog(
                "",
                0,
                "",
                "",
                PlayerSteam("", "", "", players[1]),
                ""
            )
        )
        this.matchDataList += md
        val storageRepository =
            MatchStorageRepository(context)
        storageRepository.saveMatch(md)

        scheduleMatch(context, m)

    }

    suspend fun refreshResults(matchData: MatchData?, context: Context): Boolean {
        if (matchData!!.selected) {
            try {
                val latest = matchData.getLatestMap()
                if (latest.logID == 0) {
                    if (System.currentTimeMillis() - matchData.match.time * 1000 > MilliSecondConverter.MINUTES_30
                        && matchData.mutableMapDataList.size < 2
                    ) {
                        matchData.matchState = MatchState.CANCELLED
                        matchData.buildNotification(context)
                    }
                    matchData.searchLiveLog()
                }
                if (latest.logID != 0 && latest.updateWorthy()) { //&& (System.currentTimeMillis() - latest.lastUpdated) > 30000) {
                    matchData.updateMapScore(context)
                }
            }
            catch (e: Exception) {
                Log.d("refreshResults", e.message.toString())
                NotificationHelper.showDebugNotification(
                    context, "Error while refreshing map results",
                    e.message.toString(),2)
                return false
            }
        }
        return true
    }

    suspend fun getAppStats(context: Context) {
        val storageRepository = MatchStorageRepository(context)
        appSettings = storageRepository.getAppStats()
    }

    suspend fun saveAppStats(context: Context, appSettings: AppSettings) {
        val storageRepository = MatchStorageRepository(context)
        this.appSettings = appSettings
        storageRepository.updateAppStats(appSettings)
    }

    suspend fun getLocalMatches(context: Context) {
        val storageRepository = MatchStorageRepository(context)
        matchDataList = storageRepository.getAllMatches()
    }

    suspend fun getEtf2lMatches(context: Context, page: Int) {
        val storageRepository = MatchStorageRepository(context)
        val response = RetrofitEtf2lInstance.etf2l_api.getMatches(page)
        matches = response.results.data
        storageRepository.updateMatches(matches)
        matchDataList = storageRepository.getAllMatches()
    }

    @SuppressLint("ScheduleExactAlarm")
    fun scheduleMatch(
        context: Context,
        match: Match,
    ) {

        var matchTimeMillis = match.time * 1000L
//        if (matchTimeMillis < System.currentTimeMillis()) {
//            matchTimeMillis = System.currentTimeMillis() + MilliSecondConverter.MINUTE_01
//        }
        AlarmScheduler.scheduleMatchAlarm(context, matchTimeMillis, match.id)
    }


}
