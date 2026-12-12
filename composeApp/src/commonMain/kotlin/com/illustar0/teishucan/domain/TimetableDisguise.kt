package com.illustar0.teishucan.domain

import kotlin.random.Random
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

private const val StandardBlockSize = 2
private const val MaxWeekdayBlocks = 3
private const val SaturdayCourseChancePercent = 30
private const val BaseSlotKeepChancePercent = 85
private const val AlternateSlotAddChancePercent = 20
private const val PercentRange = 100
private const val DisguiseCatalogSize = 6
private const val DisguiseClassIdBase = 10_000L

private const val AsteriskCourseTitle = "******"
private const val AsteriskTeacher = "***"
private const val AsteriskLocation = "*****"
private const val RedactedCourseTitle = "▇▇▇▇▇"
private const val RedactedTeacher = "▇▇▇"
private const val RedactedLocation = "▇▇▇▇"

private const val GoldenGamma = -0x61c8864680b583ebL
private const val MixMultiplier1 = -0x40a7b892e31b1a47L
private const val MixMultiplier2 = -0x6b2fb644ecceee15L
private const val MixShift1 = 30
private const val MixShift2 = 27
private const val MixShift3 = 31
private const val MaskSaltMultiplier = 1_000_003L

private val Weekdays = listOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

/** 决定虚拟课表课程池与排课布局的参数快照。仅用于界面展示投影，不改动持久化的真实课表。 */
data class TimetableDisguise(
    val mask: PrivacyMask,
    val seed: Long,
)

private data class DisguiseCourse(
    val classId: Long,
    val title: String,
    val teacher: String,
    val location: String,
)

private data class PeriodBlock(
    val startPeriod: Int,
    val periodSpan: Int,
    val startTime: LocalTime,
    val endTime: LocalTime,
)

/**
 * 按 [disguise] 为已加载的学期确定性地生成一套与伪装身份匹配的虚拟排课。
 *
 * 未开启隐私保护、学期尚未加载或无周次日期时原样返回。相同 [disguise] 与 [isChinese] 在任意页面与时刻总是产出一致结果。
 */
fun TimetableTerm.randomized(
    disguise: TimetableDisguise,
    isChinese: Boolean,
): TimetableTerm {
    if (!disguise.mask.isEnabled || !isLoaded || weeks.isEmpty()) return this
    val blocks = extractPeriodBlocks(units.ifEmpty { DefaultScheduleUnits })
    val catalog = disguiseCoursesFor(disguise.mask, isChinese)

    val termSeed = mixSeed(
        seed = disguise.seed,
        salt = id.hashCode().toLong() + disguise.mask.ordinal * MaskSaltMultiplier,
    )
    val termRandom = Random(termSeed)
    val courses = catalog.shuffled(termRandom)
    val baseWeekPlan = buildBaseWeekPlan(blocks, courses, termRandom)

    val disguisedWeeks = weeks.map { week ->
        val weekRandom = Random(mixSeed(termSeed, week.number.toLong()))
        val entries = buildWeekEntries(
            week = week,
            blocks = blocks,
            courses = courses,
            baseWeekPlan = baseWeekPlan,
            random = weekRandom,
        )
        week.copy(entries = entries)
    }
    return copy(weeks = disguisedWeeks)
}

/**
 * 基于 [disguise] 推算 [now] 时刻今明两天的虚拟课程日程，与课表页的 [TimetableTerm.randomized] 同源对齐。
 */
fun List<TimetableTerm>.randomizedClassAgendaAt(
    now: LocalDateTime,
    disguise: TimetableDisguise,
    isChinese: Boolean,
): ClassAgenda {
    if (!disguise.mask.isEnabled) return classAgendaAt(now, conflictChoices = emptyList())
    val today = now.date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    val covering = loadedTermsCovering(setOf(today, tomorrow)) ?: return ClassAgenda.NotFetched(today)
    return covering
        .map { term -> term.randomized(disguise, isChinese) }
        .classAgendaAt(now, conflictChoices = emptyList())
}

private fun extractPeriodBlocks(units: List<ScheduleUnit>): List<PeriodBlock> {
    if (units.isEmpty()) return emptyList()
    val candidateBlocks = groupScheduleUnitsByDayPart(units).flatMap { group ->
        group.units.chunked(StandardBlockSize).map { chunk ->
            val first = chunk.first()
            val last = chunk.last()
            val isContiguous = last.index - first.index + 1 == chunk.size
            if (isContiguous) {
                PeriodBlock(
                    startPeriod = first.index,
                    periodSpan = chunk.size,
                    startTime = first.startTime,
                    endTime = last.endTime,
                )
            } else {
                PeriodBlock(
                    startPeriod = first.index,
                    periodSpan = 1,
                    startTime = first.startTime,
                    endTime = first.endTime,
                )
            }
        }
    }
    val multiPeriodBlocks = candidateBlocks.filter { it.periodSpan >= StandardBlockSize }
    return multiPeriodBlocks.ifEmpty { candidateBlocks }
}

private fun buildBaseWeekPlan(
    blocks: List<PeriodBlock>,
    courses: List<DisguiseCourse>,
    random: Random,
): Map<DayOfWeek, List<Pair<PeriodBlock, DisguiseCourse>>> {
    val maxDaily = minOf(MaxWeekdayBlocks, blocks.size)
    val plan = LinkedHashMap<DayOfWeek, List<Pair<PeriodBlock, DisguiseCourse>>>()
    var courseCursor = 0

    for (day in Weekdays) {
        val count = random.nextInt(from = 1, until = maxDaily + 1)
        val chosenBlocks = blocks.shuffled(random).take(count).sortedBy(PeriodBlock::startPeriod)
        plan[day] = chosenBlocks.map { block ->
            val course = courses[courseCursor % courses.size]
            courseCursor++
            block to course
        }
    }
    if (random.nextInt(PercentRange) < SaturdayCourseChancePercent) {
        val saturdayBlock = blocks.random(random)
        val course = courses[courseCursor % courses.size]
        plan[DayOfWeek.SATURDAY] = listOf(saturdayBlock to course)
    }
    return plan
}

private fun buildWeekEntries(
    week: TimetableWeek,
    blocks: List<PeriodBlock>,
    courses: List<DisguiseCourse>,
    baseWeekPlan: Map<DayOfWeek, List<Pair<PeriodBlock, DisguiseCourse>>>,
    random: Random,
): List<TimetableEntry> {
    val entries = mutableListOf<TimetableEntry>()
    for (date in week.dates) {
        val daySlots = baseWeekPlan[date.dayOfWeek].orEmpty()
        val keptSlots = daySlots.filter { random.nextInt(PercentRange) < BaseSlotKeepChancePercent }.toMutableList()
        if (date.dayOfWeek in Weekdays && random.nextInt(PercentRange) < AlternateSlotAddChancePercent) {
            val occupiedStarts = keptSlots.mapTo(HashSet()) { it.first.startPeriod }
            val freeBlocks = blocks.filterNot { it.startPeriod in occupiedStarts }
            if (freeBlocks.isNotEmpty() && keptSlots.size < MaxWeekdayBlocks) {
                keptSlots += freeBlocks.random(random) to courses.random(random)
            }
        }
        for ((block, course) in keptSlots.sortedBy { it.first.startPeriod }) {
            entries += TimetableEntry(
                classId = course.classId,
                day = date.dayOfWeek,
                date = date,
                startPeriod = block.startPeriod,
                startTime = block.startTime,
                endTime = block.endTime,
                title = course.title,
                teacher = course.teacher,
                location = course.location,
                periodSpan = block.periodSpan,
            )
        }
    }
    // 若某教学周仅含少量日期且恰好全部轮空，保底在该周首个有效日期排入一门课。
    if (entries.isEmpty() && week.dates.isNotEmpty()) {
        val fallbackDate = week.dates.first()
        val fallbackBlock = blocks.first()
        val fallbackCourse = courses.first()
        entries += TimetableEntry(
            classId = fallbackCourse.classId,
            day = fallbackDate.dayOfWeek,
            date = fallbackDate,
            startPeriod = fallbackBlock.startPeriod,
            startTime = fallbackBlock.startTime,
            endTime = fallbackBlock.endTime,
            title = fallbackCourse.title,
            teacher = fallbackCourse.teacher,
            location = fallbackCourse.location,
            periodSpan = fallbackBlock.periodSpan,
        )
    }
    return entries
}

private fun mixSeed(seed: Long, salt: Long): Long {
    var z = seed + salt + GoldenGamma
    z = (z xor (z ushr MixShift1)) * MixMultiplier1
    z = (z xor (z ushr MixShift2)) * MixMultiplier2
    return z xor (z ushr MixShift3)
}

private fun disguiseCoursesFor(mask: PrivacyMask, isChinese: Boolean): List<DisguiseCourse> {
    val specs: List<Triple<String, String, String>> = when (mask) {
        PrivacyMask.None -> emptyList()
        PrivacyMask.Asterisks -> List(size = DisguiseCatalogSize) {
            Triple(AsteriskCourseTitle, AsteriskTeacher, AsteriskLocation)
        }
        PrivacyMask.Redacted -> List(size = DisguiseCatalogSize) {
            Triple(RedactedCourseTitle, RedactedTeacher, RedactedLocation)
        }
        PrivacyMask.Traveler -> travelerCourses(isChinese)
        PrivacyMask.Rover -> roverCourses(isChinese)
        PrivacyMask.Appraiser -> appraiserCourses(isChinese)
        PrivacyMask.Trailblazer -> trailblazerCourses(isChinese)
        PrivacyMask.Proxy -> proxyCourses(isChinese)
        PrivacyMask.Captain -> captainCourses(isChinese)
        PrivacyMask.Doctor -> doctorCourses(isChinese)
        PrivacyMask.Endministrator -> endministratorCourses(isChinese)
    }
    return specs.mapIndexed { index, (title, teacher, location) ->
        DisguiseCourse(
            classId = DisguiseClassIdBase + mask.ordinal * PercentRange + index,
            title = title,
            teacher = teacher,
            location = location,
        )
    }
}

private fun travelerCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("元素力导论", "丽莎", "教令院 智慧宫"),
        Triple("古符文与机关术", "珐露珊", "知论派 204"),
        Triple("雨林生态与植物学", "提纳里", "生论派 禅那园"),
        Triple("星象观测与占星术", "莱依拉", "明论派 观星台"),
        Triple("炼金术实验", "阿贝多", "素论派 实验室"),
        Triple("建筑美学与构造", "卡维", "妙论派 301"),
    )
} else {
    listOf(
        Triple("Introduction to Elementalism", "Lisa", "House of Daena"),
        Triple("Ancient Runes & Mechanisms", "Faruzan", "Haravatat 204"),
        Triple("Rainforest Ecology & Botany", "Tighnari", "Amurta Pardis Dhyai"),
        Triple("Celestial Observation", "Layla", "Rtawahist Observatory"),
        Triple("Alchemy Practicum", "Albedo", "Spantamad Lab"),
        Triple("Architectural Aesthetics", "Kaveh", "Kshahrewar 301"),
    )
}

private fun roverCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("共鸣曲线定量分析", "史考特·拉贝尔", "拉贝尔学部 101"),
        Triple("隧者外源性共鸣导论", "爱弥斯", "拉贝尔学部 302"),
        Triple("残象生态与声骸学", "白芷", "星炬实验楼 205"),
        Triple("黑海岸异常频率监测", "守岸人", "星炬观测室"),
        Triple("机械义肢与能量工程", "相里要", "稷廷工坊 401"),
        Triple("索拉里斯文明协同史", "今汐", "星炬大讲堂"),
    )
} else {
    listOf(
        Triple("Rabelle's Curve Quantitative Analysis", "Scott Rabelle", "Rabelle Hall 101"),
        Triple("Exogenous Resonance Theory", "Aemeath", "Rabelle Hall 302"),
        Triple("Tacet Discord & Echo Studies", "Baizhi", "Startorch Lab 205"),
        Triple("Anomaly Frequency Monitoring", "The Shorekeeper", "Startorch Observatory"),
        Triple("Cybernetics & Energy Engineering", "Xiangli Yao", "Court of Savantae 401"),
        Triple("Solaris-3 Civilization Studies", "Jinhsi", "Startorch Auditorium"),
    )
}

private fun appraiserCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("异象核心感知与定位", "薄荷", "伊波恩 地下室"),
        Triple("超自然古董鉴定实务", "早雾", "伊波恩 鉴定室"),
        Triple("异能环合与变轨战术", "娜娜莉", "海特洛 实训场"),
        Triple("海特洛都市传说考据", "法帝娅", "桥间地 阅览室"),
        Triple("弧盘驱动与载具改装", "翳", "海特洛 车库"),
        Triple("收容物风险评估", "阿德勒", "异象管理局 202"),
    )
} else {
    listOf(
        Triple("Anomaly Nexus Detection", "Mint", "Eibon Basement"),
        Triple("Paranormal Antique Appraisal", "Zao", "Eibon Appraisal Room"),
        Triple("Esper Cycle & Shift Tactics", "Nanally", "Hethereau Training Ground"),
        Triple("Hethereau Urban Folklore", "Fadia", "Bridgeway Reading Room"),
        Triple("Arc Disc & Vehicle Tuning", "Yi", "Hethereau Garage"),
        Triple("Containment Risk Assessment", "Adler", "Anomaly Bureau 202"),
    )
}

private fun trailblazerCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("筑梦工程学导论", "真理医生", "筑梦学院 104"),
        Triple("智识命途与博识概论", "黑塔", "折纸大礼堂"),
        Triple("谐乐作曲与音律实践", "知更鸟", "谐乐学院 琴房"),
        Triple("星际商业与财富管理", "砂金", "财富学院 308"),
        Triple("忍者真言与街头涂鸦", "乱破", "折纸艺术工坊"),
        Triple("开拓史与列车机械维护", "瓦尔特", "观景车厢"),
    )
} else {
    listOf(
        Triple("Dreamweaving Engineering", "Dr. Ratio", "Dreamweaver 104"),
        Triple("Erudition & Nous Studies", "Herta", "Paperfold Auditorium"),
        Triple("Harmonic Composition", "Robin", "Charmony Studio"),
        Triple("Interastral Wealth Management", "Aventurine", "Fortune 308"),
        Triple("Ninja Mantra & Street Graffiti", "Rappa", "Paperfold Art Studio"),
        Triple("Trailblaze History & Mechanics", "Welt", "Parlor Car"),
    )
}

private fun proxyCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("空洞萝卜路径规划", "哲", "Random Play 工作间"),
        Triple("以太适性与侵蚀防护", "铃", "赫利俄斯 实验室"),
        Triple("邦布逻辑回路维修", "恩佐", "六分街 改装店"),
        Triple("感官同步与 HDD 协议", "Fairy", "赫利俄斯 机房"),
        Triple("复古录像带编目鉴赏", "妮可", "Random Play 前台"),
        Triple("零号空洞勘探实务", "莱卡恩", "斯科特哨站"),
    )
} else {
    listOf(
        Triple("Hollow Carrot Pathfinding", "Wise", "Random Play Workshop"),
        Triple("Ether Aptitude & Protection", "Belle", "Helios Lab"),
        Triple("Bangboo Circuit Maintenance", "Enzo", "Sixth Street Garage"),
        Triple("Sensory Sync & HDD Protocol", "Fairy", "Helios Server Room"),
        Triple("Retro VHS Cataloging", "Nicole", "Random Play Counter"),
        Triple("Hollow Zero Field Survey", "Lycaon", "Scott Outpost"),
    )
}

private fun captainCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("崩坏能物理基础", "无量塔姬子", "圣芙蕾雅 201"),
        Triple("女武神战术指挥", "德丽莎", "学园长办公室"),
        Triple("圣痕构筑与实战演练", "符华", "中央训练场"),
        Triple("休伯利安舰桥实操", "爱衣·休伯利安", "休伯利安 舰桥"),
        Triple("律者档案与崩坏史", "瓦尔特·杨", "圣芙蕾雅 图书馆"),
        Triple("量子之海航行概论", "布洛妮娅", "逆熵实验室"),
    )
} else {
    listOf(
        Triple("Honkai Energy Physics", "Murata Himeko", "St. Freya 201"),
        Triple("Valkyrie Tactical Command", "Theresa", "Principal's Office"),
        Triple("Stigmata Combat Drill", "Fu Hua", "Central Training Field"),
        Triple("Hyperion Bridge Operations", "Ai Hyperion", "Hyperion Bridge"),
        Triple("Herrscher Archives & History", "Welt Yang", "St. Freya Library"),
        Triple("Sea of Quanta Navigation", "Bronya", "Anti-Entropy Lab"),
    )
}

private fun doctorCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("源石技艺理论基础", "艾雅法拉", "罗德岛 医疗部"),
        Triple("矿石病临床病理学", "凯尔希", "罗德岛 诊疗室"),
        Triple("移动城邦战术部署", "阿米娅", "罗德岛 舰桥"),
        Triple("莱茵结构工程与防御", "塞雷娅", "工程部 实训室"),
        Triple("基建排班与贸易站运营", "可露希尔", "采购部 办公室"),
        Triple("泰拉地缘政治导论", "银灰", "罗德岛 会议室"),
    )
} else {
    listOf(
        Triple("Originium Arts Fundamentals", "Eyjafjalla", "Medical Dept."),
        Triple("Oripathy Clinical Pathology", "Kal'tsit", "Clinic Room"),
        Triple("Mobile City Tactical Deployment", "Amiya", "Rhodes Island Bridge"),
        Triple("Structural Defense Engineering", "Saria", "Engineering Lab"),
        Triple("Base Logistics & Trading", "Closure", "Procurement Office"),
        Triple("Terra Geopolitics", "SilverAsh", "Conference Room"),
    )
}

private fun endministratorCourses(isChinese: Boolean): List<Triple<String, String, String>> = if (isChinese) {
    listOf(
        Triple("塔卫二拓荒与环境勘测", "佩丽卡", "帝江号 简报室"),
        Triple("集成工业系统自动化", "陈千语", "自动化装配区"),
        Triple("滑索网络与电力中继规划", "安洁莉娜", "四号谷地 基站"),
        Triple("侵蚀现象与超域防御", "狼卫", "前哨观测站"),
        Triple("源石能源转化工程", "伊冯", "终末地 研发中心"),
        Triple("协议核心维护实务", "莱万汀", "协议核心枢纽"),
    )
} else {
    listOf(
        Triple("Talos-II Frontier Survey", "Perlica", "Dijiang Briefing Room"),
        Triple("Automated Industrial Systems", "Chen Qianyu", "Assembly Sector"),
        Triple("Zipline & Power Relay Planning", "Angelina", "Valley IV Relay"),
        Triple("Blight & Ankhor Defense", "Wulfgard", "Outpost Station"),
        Triple("Originium Power Conversion", "Yvonne", "Endfield R&D Center"),
        Triple("Protocol Core Maintenance", "Laevatain", "PAC Hub"),
    )
}
