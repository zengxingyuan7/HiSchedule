package com.hischedule.app.ui.emptyroom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.EmptyRoomFilterBar
import com.hischedule.app.ui.components.EmptyRoomLocationSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.LoginRequiredHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.StateTransition
import com.hischedule.app.ui.components.WheelPickerSheet
import com.hischedule.app.ui.components.WheelSpec
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 空教室：按「第几周 / 周几 / 哪几节」问教务「这几节哪间教室没人用」。
 *
 * 数据是即时查询，不落库也不缓存——这一秒空不代表下一节还空，存下来只会骗人。
 * 因此这页没有「上次查过什么」的包袱：进来按「本周 + 今天 + 下一大节」先查一次，
 * 改条件就重查，离开页面就作废。
 *
 * 会话走的是导课留下的那一份（[ScheduleViewModel.queryEmptyRooms] 内部续票），
 * 不需要在这页再登录；票过期时提示和成绩 / 考试两页一字不差。
 */
@Composable
fun EmptyRoomScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val context = LocalContext.current
    val activeSemester by vm.activeSemester.collectAsState()
    val selectedSemester by vm.selectedSemester.collectAsState()
    // 空教室查的是「真实此刻 / 本周」：跟今天正在上的那张课表走（与今日页 / 挂件同一口径），
    // 翻看旧课表时不该把周次和学期跟着换成旧的；今天不在任何学期内才退回选中的那张。
    val semester = activeSemester ?: selectedSemester
    val state by vm.emptyRoomState.collectAsState()
    // 账号状态与考试 / 成绩 / 我的页共享同一份：离线 / 未登录直接进登录引导，不自动发查询去撞失败；
    // 确认在线后才开始查；核验中停在「正在准备查询…」。
    val accountStatus by vm.accountStatus.collectAsState()
    val accountCheckUnreachable by vm.accountCheckUnreachable.collectAsState()
    val settings by vm.settings.collectAsState()
    val sheetHost = LocalGlassSheetHost.current
    val sessionBlocked = accountStatus == AccountStatus.Offline ||
        accountStatus == AccountStatus.NotSignedIn
    val sessionReady = accountStatus == AccountStatus.Online

    val today = LocalDate.now()
    val thisWeek = currentTeachingWeek(semester, today)
    val semesterStart = semester?.startDate
    // 放寒假 / 暑假或学期前后的假期：今天不在任何教学周里。这时没有「当前第几周」，
    // 不能拿旧学期的第 1 周冒充当前周去查空教室，也不给换算出来的旧日期；直接停在假期态、不发查询。
    // 开学日未知（startDate == null）不在此列：那种情况仍按手填周次查，日期留空。
    val vacationHint: String? = if (semesterStart != null && thisWeek == null) {
        val firstMonday = semesterWeekOneMonday(semesterStart)
        if (today.isBefore(firstMonday)) "还没开学，开学后再来查空教室"
        else "学期已结束，开学后再来查空教室"
    } else {
        null
    }

    // 大节：两节一组，和课表里那块课占据的行数一致（作息是 12 节 → 1-2 … 11-12）。
    val lastPeriod = settings.periodTimes.size.coerceAtLeast(2)
    val blocks = remember(lastPeriod) { (1..lastPeriod step 2).map { it until it + 2 } }

    // 默认查「现在 / 接下来」：正在上的大节优先，没开始就下一大节，
    // 今天都结束了就切到明天第一大节；周次跟着目标日期算，跨周也是对的。
    // 但目标日期若已越出学期（学期最后一天课后，明天不在教学周内），就把目标收回
    // 到今天：否则日期仍停在明天、周次却回落成第 1 周或本学期周次，查的是错的一天。
    val (rawDefaultDate, defaultBlock) = remember(semester?.id) {
        defaultTarget(
            today = today,
            now = LocalTime.now(),
            blocks = blocks,
            starts = settings.periodTimes.map { it.start },
            ends = settings.periodTimes.map { it.end },
        )
    }
    val defaultDate = remember(rawDefaultDate, semester?.startDate) {
        clampEmptyRoomDefaultDate(rawDefaultDate, today, semester)
    }
    val totalWeeks = (semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS).coerceAtLeast(1)
    val defaultWeek = currentTeachingWeek(semester, defaultDate) ?: thisWeek ?: 1
    var week by remember(semester?.id) { mutableIntStateOf(defaultWeek) }
    var day by remember(semester?.id) { mutableIntStateOf(defaultDate.dayOfWeek.value) }
    // 当前筛选的周次 + 星期对应的具体年月日：和课表页同一套周一起点换算，
    // 让用户一眼确认查的是哪一天；开学日未知时给 null（不编日期）。
    val queryDate: LocalDate? = remember(semester?.startDate, week, day) {
        semester?.startDate?.let { start ->
            semesterWeekOneMonday(start)
                .plusWeeks((week - 1).toLong())
                .plusDays((day - 1).toLong())
        }
    }
    var pickedBlocks by remember(semester?.id) { mutableStateOf(setOf(defaultBlock.first)) }
    // 校区默认值：优先湖光（主校区，绝大多数课在这边），没有就取教务给的第一项。
    // 上次进过这页时状态里已经有校区和楼栋，首帧直接取用：不然会先画一帧
    // 「选好楼栋后开始查询」再跳成结果。
    val initialCampusId = remember {
        state.campuses.firstOrNull { it.name.contains("湖光") }?.id
            ?: state.campuses.firstOrNull()?.id
    }
    var campusId by remember { mutableStateOf(initialCampusId) }
    /** 选中的楼栋（`JXLDM`）；null = 还没选，选好后才开始查询。 */
    var buildingId by remember {
        mutableStateOf(
            initialCampusId?.let { cid ->
                state.buildings
                    .takeIf { state.buildingsCampusId == cid }
                    ?.let { list ->
                        val remembered = vm.rememberedEmptyRoomBuilding(cid)
                        list.firstOrNull { it.id == remembered }?.id ?: list.firstOrNull()?.id
                    }
            },
        )
    }
    /** 进页面自动选过楼栋没有：只在进页面选一次，面板里换校区不自动选。 */
    var autoPicked by remember { mutableStateOf(buildingId != null) }
    /** 已生效楼栋的显示名：面板里只切校区（草稿）不动这里，当前查询的显示也不变。 */
    var appliedBuildingName by remember {
        mutableStateOf(
            state.buildings
                .takeIf { state.buildingsCampusId == campusId }
                ?.firstOrNull { it.id == buildingId }
                ?.name,
        )
    }
    /** 地点面板里的草稿校区：选中楼栋前不改已生效校区，也不动当前结果。 */
    var draftCampusId by remember { mutableStateOf<String?>(null) }

    // 刷新按钮：条件没变也要重查一次，靠这个记数把 LaunchedEffect 再点一次火。
    var reloadToken by remember { mutableIntStateOf(0) }

    // 勾了 1-2、3-4 这种连着的大节时，合并成一段（1-4）再往下走：
    // 教务那边是按位或查「这几节全空」，连着的和不连着的语义一样，只是分开写会把
    // 摘要念成「1-2、3-4」、把一次查询拆成两段读。合并只影响「怎么读」，不影响结果。
    val mergedRanges = remember(pickedBlocks, lastPeriod) {
        mergeSelectedBlocks(pickedBlocks, lastPeriod)
    }
    val sections = remember(mergedRanges) { mergedRanges.flatMap { it.toList() } }

    // 进页实际请求一次教务核验会话（共享账号离线态，和考试 / 成绩页同一口径）。
    LaunchedEffect(Unit) { vm.syncAccountSession(context) }

    // 进页面先把校区清单读回来；楼栋按校区单独拉（切换校区就刷新）。
    // 离线 / 未登录 / 还没判定完 / 假期中时不发自动请求。
    LaunchedEffect(semester?.id, sessionReady, vacationHint) {
        if (vacationHint == null && semester != null && sessionReady) vm.loadEmptyRoomOptions(context)
    }

    // 校区默认值：优先湖光（主校区，绝大多数课在这边），没有就取教务给的第一项。
    // 只在还没选过时落一次；用户手动换过就不再覆盖。
    LaunchedEffect(state.campuses) {
        if (campusId == null) {
            campusId = state.campuses.firstOrNull { it.name.contains("湖光") }?.id
                ?: state.campuses.firstOrNull()?.id
        }
    }

    // 校区一变就读该校区真正有的楼栋（教务移动端切校区调的同一个接口）。
    LaunchedEffect(campusId, sessionReady, vacationHint) {
        if (!sessionReady || vacationHint != null) return@LaunchedEffect
        val id = campusId ?: return@LaunchedEffect
        vm.loadEmptyRoomBuildings(context, id)
    }

    // 进页面自动选一栋楼、直接开始查：优先上次在这个校区选过的，没有就取清单第一栋。
    // 只在进页面时选这一次；之后在面板里换校区不自动选，等用户点楼栋（和网页一致）。
    LaunchedEffect(campusId, state.buildingsCampusId, state.buildings) {
        if (autoPicked) return@LaunchedEffect
        val cid = campusId ?: return@LaunchedEffect
        if (state.buildingsCampusId != cid || state.buildings.isEmpty()) return@LaunchedEffect
        val remembered = vm.rememberedEmptyRoomBuilding(cid)
        val picked = state.buildings.firstOrNull { it.id == remembered }
            ?: state.buildings.first()
        buildingId = picked.id
        appliedBuildingName = picked.name
        autoPicked = true
    }

    val campusName = state.campuses.firstOrNull { it.id == campusId }?.name ?: "未选择校区"

    // 条件一变就重查；连点多枚节次时只发最后一次（200ms 内的抖动合掉）。
    // 没选楼栋不查：楼栋是查询条件（`lh`），选好楼栋后才发请求。
    // 进页面第一次查询不等：上一回留在状态里的结果可能是别的条件的，晚 200ms 清
    // 掉会先挂在屏幕上闪一下。
    var firstQuery by remember { mutableStateOf(true) }
    LaunchedEffect(week, day, sections, campusId, buildingId, semester?.id, reloadToken, sessionReady, vacationHint) {
        val cid = campusId
        val bid = buildingId
        if (vacationHint == null && sessionReady && semester?.id != null && cid != null && bid != null) {
            if (!firstQuery) delay(200)
            firstQuery = false
            vm.queryEmptyRooms(
                context = context,
                semester = semester,
                week = week,
                dayOfWeek = day,
                sections = sections,
                campusId = cid,
                campusName = campusName,
                buildingId = bid,
            )
        }
    }

    // 校区 + 楼栋双重标记：切换时旧结果被这层挡住，不会短暂挂着上一处房间。
    val roomsInCampus = state.rooms.takeIf {
        state.resultsCampusId == campusId && state.resultsBuildingId == buildingId
    }.orEmpty()
    ScrollPage(
        topBar = {
            PageTopBar(
                title = "空教室查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "重新查询",
                actionIconEnabled = !sessionBlocked,
                actionIconRotating = state.loading || state.optionsLoading || state.buildingsLoading,
                onActionIcon = {
                    if (sessionReady) {
                        reloadToken++
                        if (state.campuses.isEmpty()) vm.loadEmptyRoomOptions(context)
                        campusId?.let { id ->
                            if (state.buildingsCampusId != id || state.buildings.isEmpty()) {
                                vm.loadEmptyRoomBuildings(context, id)
                            }
                        }
                    } else {
                        // 未判定完：等核验结果；确认离线就留在登录引导，不发查询。
                        vm.syncAccountSession(context)
                    }
                },
            )
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = AppSpacing.Xxl,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        if (semester == null) {
            HintSlot { CenteredHint("先导入一张课表，才知道要查哪个学期") }
            return@ScrollPage
        }

        Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
            if (vacationHint == null) {
                EmptyRoomFilterBar(
                week = week,
                dayOfWeek = day,
                date = queryDate,
                blocks = blocks,
                lastPeriod = lastPeriod,
                selectedBlocks = pickedBlocks,
                campusName = campusName,
                buildingName = appliedBuildingName,
                onPickWeek = {
                    sheetHost?.show { close ->
                        WheelPickerSheet(
                            title = "选择周次",
                            columns = listOf(
                                WheelSpec(
                                    values = (1..totalWeeks).map { "第 $it 周" },
                                    initialIndex = (week - 1).coerceIn(0, totalWeeks - 1),
                                ),
                            ),
                            onDismiss = close,
                            onConfirm = { picked ->
                                week = (picked.firstOrNull() ?: week - 1) + 1
                                close()
                            },
                        )
                    }
                },
                onPickDay = { day = it },
                onToggleBlock = { start ->
                    pickedBlocks = if (start in pickedBlocks) {
                        pickedBlocks - start
                    } else {
                        pickedBlocks + start
                    }
                },
                onPickLocation = {
                    // 面板里切校区是高频动作：顺手把其余校区的楼栋在后台补齐，
                    // 切过去时直接命中缓存。面板以当前已生效的校区为起点。
                    vm.prefetchEmptyRoomBuildings(context)
                    campusId?.let { vm.loadEmptyRoomBuildings(context, it) }
                    draftCampusId = campusId
                    sheetHost?.show { close ->
                        val draftCampus = draftCampusId
                        EmptyRoomLocationSheet(
                            campuses = state.campuses,
                            selectedCampusId = draftCampus,
                            buildings = if (draftCampus != null &&
                                state.buildingsCampusId == draftCampus
                            ) {
                                state.buildings
                            } else {
                                emptyList()
                            },
                            // 面板选中态跟着草稿校区：切到别的校区看的是那个校区上次选过的楼，
                            // 切回当前校区才显示正在生效的那栋。
                            selectedBuildingId = if (draftCampus == campusId) {
                                buildingId
                            } else {
                                draftCampus?.let { vm.rememberedEmptyRoomBuilding(it) }
                            },
                            optionsLoading = state.optionsLoading,
                            buildingsLoading = state.buildingsLoading ||
                                (draftCampus != null && state.buildingsCampusId != draftCampus),
                            // 只切校区：记在草稿里、换楼栋列表，不改已生效校区也不重查。
                            onCampusPick = { picked ->
                                if (picked != draftCampusId) {
                                    draftCampusId = picked
                                    vm.loadEmptyRoomBuildings(context, picked)
                                }
                            },
                            // 真正点了楼栋才把「校区 + 楼栋」一起生效并开始查询。
                            onBuildingPick = { picked ->
                                val targetCampus = draftCampusId ?: campusId
                                if (targetCampus != null) {
                                    appliedBuildingName = state.buildings
                                        .takeIf { state.buildingsCampusId == targetCampus }
                                        ?.firstOrNull { it.id == picked }
                                        ?.name
                                    campusId = targetCampus
                                    buildingId = picked
                                    vm.rememberEmptyRoomBuilding(targetCampus, picked)
                                }
                                close()
                            },
                            onDismiss = close,
                        )
                    }
                },
            )
            }

            // 开学日没设置时周次是手填的：写在页面上，不假装知道现在是第几周。
            if (semesterStart == null) {
                PageNote("开学日未设置，周次请手动确认。")
            }

            // 这页有六七种提示态（等楼栋、等查询、没读到、没空教室）和结果列表：
            // 先把当前该显示哪一屏收敛成一个数据，再交给 StateTransition 统一淡入淡出。
            val pane: EmptyRoomPane = when {
                // 放假期间没有当前教学周：不显示筛选也不发查询，直接说清现在不在学期内。
                vacationHint != null -> EmptyRoomPane.Hint(vacationHint, asEmpty = true)
                // 账号离线（与考试 / 成绩页共享）或从未登录：不等自动查询失败，直接给登录引导。
                sessionBlocked -> EmptyRoomPane.LoginRequired
                // 本地票据还没判定完：先停在加载态，别抢着发请求；网络不通没得出
                // 结论时（仍是 Unknown）说清「无法确认」而不是一直转圈。
                !sessionReady -> EmptyRoomPane.Hint(
                    if (accountCheckUnreachable) {
                        "无法确认登录状态，请检查网络后重试"
                    } else {
                        "正在准备查询…"
                    },
                )
                // 会话失效（没登录 / 过期）统一走登录引导，页面里就有「去登录」，
                // 不再靠全局 Snackbar 一闪而过；其它失败照旧显示具体错误。
                state.error != null && state.sessionExpired &&
                    state.resultsCampusId == campusId &&
                    state.resultsBuildingId == buildingId ->
                    EmptyRoomPane.LoginRequired
                state.error != null &&
                    state.resultsCampusId == campusId &&
                    state.resultsBuildingId == buildingId ->
                    EmptyRoomPane.Hint(state.error.orEmpty())
                // 校区一条都没读回来：以前这里会一直停在「正在准备查询…」——
                // 那句话是假的，其实什么都没在跑（教务没登录、会话过期、网络不通都会走这里）。
                // 说清事实并给出下一步，用户才知道是去登录还是点刷新。
                campusId == null && !state.optionsLoading && state.campuses.isEmpty() &&
                    state.sessionExpired ->
                    EmptyRoomPane.LoginRequired
                campusId == null && !state.optionsLoading && state.campuses.isEmpty() ->
                    EmptyRoomPane.Hint("没读到校区，点右上角刷新重试")
                // 节次没选时查询会直接返回，先把这个前提说清楚。
                sections.isEmpty() -> EmptyRoomPane.Hint("先选要用的节次")
                // 楼栋读取中的提示只属于「还没生效楼栋」的首次进入：已经查着的当前结果
                // 不因面板里浏览别的校区而被顶掉。
                buildingId == null && campusId != null &&
                    (state.buildingsCampusId != campusId || state.buildingsLoading) ->
                    EmptyRoomPane.Hint("正在读取楼栋…")
                buildingId == null && campusId != null &&
                    state.buildingsCampusId == campusId && state.buildings.isEmpty() ->
                    EmptyRoomPane.Hint("没读到这个校区的楼栋，点右上角刷新重试")
                // 楼栋必选：和网页一样，选好楼栋才发查询。
                buildingId == null -> EmptyRoomPane.Hint("点上方地点，选好楼栋后开始查询")
                state.resultsCampusId != campusId || state.resultsBuildingId != buildingId ->
                    EmptyRoomPane.Hint(if (state.loading) "正在查询空教室…" else "正在准备查询…")
                !state.queried || (state.loading && roomsInCampus.isEmpty()) ->
                    EmptyRoomPane.Hint(
                        when {
                            state.optionsLoading -> "正在读取校区…"
                            state.loading -> "正在查询空教室…"
                            else -> "正在准备查询…"
                        },
                    )
                roomsInCampus.isEmpty() -> EmptyRoomPane.Hint("这节这栋楼没有空教室", asEmpty = true)
                else -> EmptyRoomPane.Results
            }
            StateTransition(state = pane, label = "emptyRoomPane") { currentPane ->
                when (currentPane) {
                    is EmptyRoomPane.Hint -> HintSlot {
                        if (currentPane.asEmpty) {
                            EmptyHint(icon = AppIcons.DoorOpen, text = currentPane.text)
                        } else {
                            CenteredHint(currentPane.text)
                        }
                    }
                    EmptyRoomPane.LoginRequired -> HintSlot {
                        LoginRequiredHint(
                            icon = AppIcons.DoorOpen,
                            verb = "查询空教室",
                            // 离线才说「登录已过期」，未登录说「登录教务后可…」。
                            expired = accountStatus == AccountStatus.Offline,
                            onLogin = onOpenLogin,
                        )
                    }
                    EmptyRoomPane.Results -> Column(
                        verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap),
                    ) {
                        // 教务已按楼栋 + 教室号排好，这里只管分组：一组一张卡，标题写明几间。
                        // 按 `lh` 查回来的都是同一栋，正常只有一组；兜底接口偶尔混入别的楼。
                        val grouped = remember(roomsInCampus) {
                            roomsInCampus.groupBy { it.building }
                                .entries
                                .sortedByDescending { it.value.size }
                        }
                        // 结果头：先回答「哪里、有几间、什么时候查的」。
                        // 正常只有一栋，楼栋名和总数合成一行（「博文楼 · 41 间空教室」），
                        // 卡片不再重复写楼栋标题；兜底混入多栋时才单独报总数，各卡片标自己的楼栋与间数。
                        val headline = if (grouped.size == 1) {
                            val building = grouped.first().key.ifBlank { null }
                            listOfNotNull(building, "${roomsInCampus.size} 间空教室").joinToString(" · ")
                        } else {
                            "${roomsInCampus.size} 间空教室"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsStyle.ScreenPadding),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = headline,
                                style = AppTabular,
                                fontSize = AppType.RowTitle,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                            )
                            Spacer(Modifier.weight(1f))
                            val stamp = when {
                                state.loading -> "查询中…"
                                else -> state.queriedAt?.let { "${it.format(TimeFormatter)} 更新" }.orEmpty()
                            }
                            if (stamp.isNotEmpty()) {
                                Text(
                                    text = stamp,
                                    style = AppTabular,
                                    fontSize = AppType.BodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        grouped.forEach { (building, rooms) ->
                            SettingsCard(
                                title = if (grouped.size > 1) {
                                    "$building · ${rooms.size} 间"
                                } else {
                                    null
                                },
                                dividerStart = SettingsStyle.DividerStartNoIcon,
                            ) {
                                rooms.forEachIndexed { index, room ->
                                    if (index > 0) SettingsDivider()
                                    EmptyRoomRow(room)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一间教室：教室号 + 楼层类别 + 座位数。不可点——点进去也没有更多内容。 */
@Composable
private fun EmptyRoomRow(room: EmptyRoom) {
    SettingsRow(
        title = room.displayName,
        subtitle = room.detail.ifEmpty { null },
        value = room.seatsText,
        valueColor = TextSecondary,
        showChevron = false,
    )
}

// ---------------------------------------------------------------- 文案与小工具

/**
 * 勾选的大节 → 连续的节次区间（含端点）。
 *
 * `{1, 3}`（1-2 节 + 3-4 节）→ `1..4`；`{1, 9}` → `1..2`、`9..10`。
 * 教务按位或查「这几节全空」，连着与不连着等价；合并后查询还是同一组节次，
 * 页面只把连续大节折成一段，少一次无意义的拆查询。
 */
private fun mergeSelectedBlocks(picked: Set<Int>, lastPeriod: Int): List<IntRange> {
    if (picked.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var from = -1
    var to = -1
    picked.sorted().forEach { start ->
        val end = (start + 1).coerceAtMost(lastPeriod)
        // 上一段正好接在这段前面（大节间隔 2）就连上。
        if (from >= 0 && start == to + 1) {
            to = end
        } else {
            if (from >= 0) ranges += from..to
            from = start
            to = end
        }
    }
    if (from >= 0) ranges += from..to
    return ranges
}

/**
 * 进来默认查哪一段：正在上的大节 → 还没开始的第一大节 → 明天第一大节。
 *
 * 不再「今天上完了就查最后一节」：那一节已经过去，查出来的空教室没有意义。
 * 日期一起返回，调用方才能用同一天去算教学周，跨周时不会拿今天的周次配明天的星期。
 */
private fun defaultTarget(
    today: LocalDate,
    now: LocalTime,
    blocks: List<IntRange>,
    starts: List<LocalTime>,
    ends: List<LocalTime>,
): Pair<LocalDate, IntRange> {
    if (starts.isEmpty()) return today to blocks.first()
    val current = blocks.firstOrNull { block ->
        val start = starts.getOrNull(block.first - 1) ?: return@firstOrNull false
        val end = ends.getOrNull(block.last - 1) ?: return@firstOrNull false
        !now.isBefore(start) && now.isBefore(end)
    }
    if (current != null) return today to current
    val next = blocks.firstOrNull { block ->
        starts.getOrNull(block.first - 1)?.isAfter(now) == true
    }
    return if (next != null) today to next else today.plusDays(1) to blocks.first()
}

/**
 * 默认目标日期越出学期时（如学期最后一天课后默认落到明天），把日期收回 [today]。
 *
 * 开学日未知时无法判断学期范围，原样返回（仍按手填周次查，日期留空）。
 */
internal fun clampEmptyRoomDefaultDate(
    rawDate: LocalDate,
    today: LocalDate,
    semester: com.hischedule.app.domain.Semester?,
): LocalDate {
    if (semester?.startDate == null) return rawDate
    return if (currentTeachingWeek(semester, rawDate) == null) today else rawDate
}

/** 结果头的「21:47 更新」。 */
private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 空教室页当前该显示的那一屏：一种提示（文案不同即不同状态）或结果列表。
 *
 * 只用来给 [StateTransition] 当状态键：两个 `Hint` 只有文案完全一样才算同一状态，
 * 所以「正在读取楼栋…」→「正在查询空教室…」会播一次淡入，而结果刷新期间一直停在
 * [Results]、不会因为更换条件把已在看的列表整块淡掉。
 */
private sealed interface EmptyRoomPane {
    data class Hint(val text: String, val asEmpty: Boolean = false) : EmptyRoomPane
    // 从没登录过、连校区都读不到：这不是网络问题，是缺一份教务会话。
    data object LoginRequired : EmptyRoomPane
    data object Results : EmptyRoomPane
}
