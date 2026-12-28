package org.voegtle.weatherwidget.diagram

import org.voegtle.weatherwidget.diagram.DiagramSheet.LONGTERM
import org.voegtle.weatherwidget.diagram.DiagramSheet.SHORTTERM

enum class DiagramSheet(val baseUrl: String) {
    LONGTERM("https://docs.google.com/spreadsheets/d/1ahkm9SDTqjYcsLgKIH5yjmqlAh6dKxgfIrZA5Dt9L3o/pubchart"),
    SHORTTERM("https://docs.google.com/spreadsheets/d/1eWZ9CoA004HtqDuZWaoeUrhytwkmzCZ9pRlxxw_2gO8/pubchart")
}

enum class DiagramEnum(val sheet: DiagramSheet, val oid: String) {
    temperature7days(SHORTTERM, "291472484"),
    average7days(SHORTTERM, "1780492499"),
    summerdays(LONGTERM, "1930952138"),
    summerdays2025(LONGTERM, "1457711726"),
    winterdays(LONGTERM, "1263621912"),
    winterdays2025(LONGTERM, "9566125"),
    rain(LONGTERM, "477091892"),
    pb_bali_leo(SHORTTERM, "738029596"),

    paderborn_2days(SHORTTERM, "426012227"),
    paderborn_30days(LONGTERM, "183626445"),
    paderborn_year(LONGTERM, "747368525"),
    paderborn_lastyear(SHORTTERM, "2118924146"),

    freiburg_2days(SHORTTERM, "145042526"),
    freiburg_wind(SHORTTERM, "1045869484"),
    freiburg_sun(SHORTTERM, "1389975220"),
    freiburg_barometer(SHORTTERM, "669585192"),
    freiburg_30days(LONGTERM, "1650739963"),
    freiburg_year(LONGTERM, "1963429675"),
    freiburg_daily_max(LONGTERM, "443191652"),
    freiburg_lastyear(SHORTTERM, "1557105940"),

    bonn_2days(SHORTTERM, "529970705"),
    bonn_wind(SHORTTERM, "914845123"),
    bonn_30days(LONGTERM, "1771661938"),
    bonn_year(LONGTERM, "2014590801"),
    bonn_lastyear(SHORTTERM, "1706278998"),

    bali_7days(SHORTTERM, "376041681"),
    bali_paderborn(SHORTTERM, "1754363161"),
    bali_wind(SHORTTERM, "1959064763"),
    bali_humidity(SHORTTERM, "1408859930"),
    bali_power(SHORTTERM, "289215059"),
    bali_solar_average(LONGTERM, "1436294735"),
    bali_solar_production(LONGTERM, "1374758201"),
    bali_30days(LONGTERM, "1067873495"),
    bali_lastyear(SHORTTERM, "583402693"),

    mobil_7days(SHORTTERM, "1380559031"),
    mobil_wind(SHORTTERM, "1116320937"),
    mobil_30days(LONGTERM, "1042389001"),
    mobil_freiburg(SHORTTERM, "1683337276"),

    leo_30days(LONGTERM, "1610295076"),
    leo_lastyear(SHORTTERM, "322622774"),
    leo_regen(SHORTTERM, "1205500547"),
    leo_barometer(SHORTTERM, "1474051069"),
    leo_power(SHORTTERM, "26392282"),
    leo_wind(SHORTTERM, "75598496"),
    leo_solar_average(LONGTERM, "1485103805"),
    leo_solar_production(LONGTERM, "1189452944"),

    herzo_regen(SHORTTERM, "1655654633"),
    herzo_wind(SHORTTERM, "1843697553"),
    herzo_lastyear(SHORTTERM, "2068675477"),
    herzo_30days(LONGTERM, "951457656"),
    family_weather(SHORTTERM, "1089204796"),

    magdeburg_regen(SHORTTERM, "2090578754"),
    magdeburg_wind(SHORTTERM, "1951689780"),
    magdeburg_humidity(SHORTTERM, "808641441"),
    magdeburg_paderborn_freiburg(SHORTTERM, "439313787"),
    magedburg_30days(LONGTERM, "446471860"),
    magedburg_lastyear(SHORTTERM, "968375379"),

    shenzhen_7days(SHORTTERM, "1981128132"),
    shenzhen_30days(LONGTERM, "1526059248"),
    shenzhen_lastyear(SHORTTERM, "2094649277"),

    paderborn20_solarradiation(SHORTTERM, "443476029"),
    paderborn20_barometer(SHORTTERM, "445461471"),

    grossenbrode_7days(SHORTTERM, "261843084"),
    grossenbrode_rain(SHORTTERM, "13034604"),
    grossenbrode_solarradiation(SHORTTERM, "888246956"),
    grossenbrode_wind(SHORTTERM, "1669173523");

    val interactiveUrl: String
        get() = "${sheet.baseUrl}?oid=$oid&format=interactive"

    val htmlFilename: String
        get() = "$this.html"

    val filename: String
        get() = "$this.png"
}
