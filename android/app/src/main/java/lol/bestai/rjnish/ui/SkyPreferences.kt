package lol.bestai.rjnish.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import lol.bestai.rjnish.R
import lol.bestai.rjnish.data.*

private val panelShape = RoundedCornerShape(21.dp)
private val violet get() = if (DuetIsDark) Color(0xffc4afff) else Color(0xff7353b6)

@Composable
private fun Glyph(id: Int, tint: Color = DuetInk, size: Int = 21, label: String? = null) {
    Icon(painterResource(id), label, Modifier.size(size.dp), tint = tint)
}

@Composable
private fun PreferencePage(title: String, close: () -> Unit, actions: @Composable RowScope.() -> Unit,
                           content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = close)
    val focus = LocalFocusManager.current
    LaunchedEffect(title) { focus.clearFocus() }
    Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = DuetCanvas) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal=17.dp)) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=8.dp), verticalAlignment=Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f).padding(top=7.dp),fontFamily=RjnishEditorialDisplay,
                    fontWeight=FontWeight.Bold,fontSize=34.sp,color=DuetInk)
                actions()
                RoundAction(R.drawable.sky_ic_x,"Close",close)
            }
            content()
        }
    }
}

@Composable
private fun RoundAction(icon:Int, label:String, click:()->Unit) {
    IconButton(click) {
        Box(Modifier.size(40.dp).background(DuetCard,CircleShape),contentAlignment=Alignment.Center) {
            Glyph(icon,label=label)
        }
    }
}

@Composable
private fun Section(title:String, hint:String="", toggle:(()->Unit)?=null) {
    Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),fontFamily=RjnishEditorialDisplay,fontSize=22.sp,fontWeight=FontWeight.Bold,color=DuetInk)
        if(toggle!=null) Text(hint,Modifier.clip(CircleShape).clickable(onClick=toggle).padding(horizontal=6.dp,vertical=8.dp),
            fontFamily=AnthropicSans,fontSize=13.sp,fontWeight=FontWeight.Bold,color=GlassAction)
        else if(hint.isNotBlank()) Caption(hint)
    }
}

@Composable
private fun Caption(value:String,modifier:Modifier=Modifier) {
    Text(value,modifier,fontFamily=AnthropicSans,fontSize=12.sp,lineHeight=17.sp,color=DuetInkSecondary,
        maxLines=2,overflow=TextOverflow.Ellipsis)
}

@Composable
private fun Mark() {
    Box(Modifier.size(21.dp).background(GlassAction,CircleShape),contentAlignment=Alignment.Center) {
        Glyph(R.drawable.sky_ic_check,DuetCanvas,15)
    }
}

@Composable
private fun Panel(body:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().clip(panelShape).background(DuetCard)
        .border(.6.dp,DuetBorder,panelShape),content=body)
}

@Composable
private fun PreferenceRow(icon:Int, title:String, tone:Color=GlassAction, value:String="", detail:String="",
                          divider:Boolean=true, selected:Boolean?=null, enabled:Boolean=true, click:()->Unit) {
    if(divider) HorizontalDivider(Modifier.padding(start=62.dp,end=14.dp),thickness=.5.dp,color=DuetBorder)
    val action = if(selected==null) Modifier.clickable(enabled=enabled,onClick=click)
        else Modifier.selectable(selected,enabled,Role.RadioButton,onClick=click)
    Row(Modifier.fillMaxWidth().background(if(selected==true) GlassAction.copy(alpha=.10f) else Color.Transparent)
        .then(action).heightIn(min=if(detail.isBlank()) 50.dp else 58.dp).padding(horizontal=13.dp, vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(37.dp).background(tone.copy(alpha=.12f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center) {
            Glyph(icon,tone)
        }
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=14.sp,lineHeight=19.sp,fontWeight=FontWeight.Bold,fontFamily=AnthropicSans,
                color=if(enabled) DuetInk else DuetInkMuted,maxLines=2,overflow=TextOverflow.Ellipsis)
            if(detail.isNotEmpty()) Caption(detail,Modifier.padding(top=2.dp))
        }
        if(value.isNotBlank()) Caption(value,Modifier.widthIn(max=104.dp))
        when {
            selected==true -> Mark()
            selected==null && enabled -> Glyph(R.drawable.sky_ic_chevronright,DuetInkSecondary,16)
        }
    }
}

@Composable
private fun ThemeSamples(themeMode:String, select:(String)->Unit) {
    val day=painterResource(R.drawable.sky_day)
    val night=painterResource(R.drawable.sky_night)
    Row(horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        for ((key,label) in listOf("system" to "Auto","light" to "Light","dark" to "Dark")) {
            val chosen=themeMode==key
            val shape=RoundedCornerShape(16.dp)
            Column(Modifier.weight(1f).selectable(chosen,role=Role.RadioButton,onClick={select(key)}),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.72f)
                    .then(if(chosen) Modifier.border(2.dp,GlassAction,shape) else Modifier)
                    .padding(3.dp).clip(RoundedCornerShape(13.dp))) {
                    Image(if(key=="dark") night else day,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                    if(key=="system") Image(night,null,Modifier.matchParentSize().drawWithContent {
                        val wedge=Path().apply {
                            moveTo(size.width*.57f,0f); lineTo(size.width,0f)
                            lineTo(size.width,size.height); lineTo(size.width*.4f,size.height); close()
                        }
                        clipPath(wedge) { this@drawWithContent.drawContent() }
                    },contentScale=ContentScale.Crop)
                    if(chosen) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)) { Mark() }
                }
                Text(label,Modifier.padding(top=4.dp),fontFamily=AnthropicSans,fontSize=13.sp,fontWeight=FontWeight.Bold,
                    color=if(chosen) GlassAction else DuetInk)
            }
        }
    }
}

@Composable
fun ProfileUsageSheet(engine:EngineStatus, quotas:List<QuotaItem>, themeMode:String, onSelectThemeMode:(String)->Unit,
                      modelLabel:String, onModels:()->Unit, onCharacter:()->Unit, onOpenUsage:()->Unit,
                      onOpenCloud:()->Unit, onOpenSettings:()->Unit, onDismiss:()->Unit) {
    fun open(next:()->Unit) { onDismiss(); next() }
    val remaining=quotas.firstOrNull { it.window.equals("5h",true) }?.remainingPct ?: quotas.minOfOrNull { it.remainingPct }
    PreferencePage("Settings",onDismiss,{ RoundAction(R.drawable.sky_ic_layers,"Models") { open(onModels) } }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=18.dp)) {
            Box(Modifier.fillMaxWidth().heightIn(min=125.dp).clip(panelShape)) {
                Image(painterResource(if(DuetIsDark) R.drawable.sky_night else R.drawable.sky_day),null,
                    Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xee19294d),
                    Color(0xaa21365c),Color.Transparent))))
                Row(Modifier.align(Alignment.CenterStart).padding(16.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(52.dp).background(Color(0xffc9daff),CircleShape),contentAlignment=Alignment.Center) {
                        Text("R",color=Color(0xff263c70),fontWeight=FontWeight.Bold,fontSize=25.sp,fontFamily=AnthropicSans)
                    }
                    Column {
                        Text("My phone",fontFamily=RjnishEditorialDisplay,fontWeight=FontWeight.Bold,fontSize=27.sp,color=Color.White)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(if(engine.online) Color(0xff78ddc0) else Color(0xffffbe8e),CircleShape))
                            Text(if(engine.online) "Connected" else if(engine.checking) "Connecting…" else "Offline",
                                Modifier.padding(start=6.dp),color=Color.White,fontFamily=AnthropicSans,fontSize=12.sp)
                        }
                    }
                }
            }
            Section("Appearance")
            ThemeSamples(themeMode,onSelectThemeMode)
            Section("Personalization")
            Panel {
                PreferenceRow(R.drawable.sky_ic_palette,"Character & color",DuetAmber,divider=false) { open(onCharacter) }
                PreferenceRow(R.drawable.sky_ic_sparkles,"Models",value=modelLabel) { open(onModels) }
                PreferenceRow(R.drawable.sky_ic_database,"Memory & usage",DuetSage,remaining?.let { "$it% left" }.orEmpty()) { open(onOpenUsage) }
            }
            Section("Connection")
            Panel {
                PreferenceRow(R.drawable.sky_ic_wifi,"Linux",if(engine.online) DuetSage else DuetAmber,
                    engine.batteryPct?.takeIf { engine.online }?.let { "$it%" }.orEmpty(),
                    if(engine.online) "Connected via "+engine.routeLabel else "Connection settings",divider=false) { open(onOpenSettings) }
                PreferenceRow(R.drawable.sky_ic_cloud,"Antigravity Cloud") { open(onOpenCloud) }
            }
        }
    }
}

internal fun modelChoices(models:List<ModelOption>, current:String, default:String, query:String, expanded:Boolean):List<ModelOption> {
    val options = models.filter { it.id.isNotBlank() }.distinctBy { it.id }
    val first = listOfNotNull(
        options.find { it.id==current },
        options.find { it.id==default || it.label==default },
        options.find { it.id.startsWith("auto/") },
        options.find { it.id.startsWith("local/") },
        options.find { parseModelDisplay(it.id,it.label).family=="Gemini" }
    )
    val all = (listOf(ModelOption("","Auto",subtitle=default)) + first + options).distinctBy { it.id }
    if(query.isNotBlank()) return all.filter {
        listOf(it.id,it.label,it.subtitle,it.badge,parseModelDisplay(it.id,it.label).family).any { field ->
            field.contains(query.trim(),ignoreCase=true)
        }
    }
    return if(expanded) all else all.take(5)
}

private fun displayName(m:ModelOption) = when {
    m.id=="auto/smart" -> "Smart routing"
    m.id.startsWith("local/") -> m.label.removePrefix("Local — ")
    else -> parseModelDisplay(m.id,m.label).displayName.ifBlank { m.id.substringAfterLast('/') }
}

@Composable
private fun Choice(m:ModelOption, autoName:String, first:Boolean, picked:Boolean, click:()->Unit) {
    val parsed=parseModelDisplay(m.id,m.label,m.badge)
    val (icon,tint) = when {
        m.id.isBlank() -> R.drawable.sky_ic_sparkles to GlassAction
        m.id.startsWith("auto/") -> R.drawable.sky_ic_compass to DuetAmber
        m.id.startsWith("local/") -> R.drawable.sky_ic_laptop to DuetSage
        parsed.family=="Gemini" -> R.drawable.sky_ic_zap to GlassAction
        parsed.family=="Codex" -> R.drawable.sky_ic_orbit to violet
        else -> R.drawable.sky_ic_cloud to GlassAction
    }
    val detail=when {
        m.id.isBlank() -> if(autoName=="Auto") "Use the default model" else "Uses $autoName"
        !m.available -> m.subtitle.ifBlank { "Currently unavailable" }
        m.id=="auto/smart" -> if(m.subtitle.contains("local-only",true)) "Linux only · Private" else "Linux first, cloud when needed"
        m.id.startsWith("local/") -> "Private · Runs on Linux"
        else -> listOfNotNull(parsed.family.takeUnless { it=="Other" },parsed.tierBadge,m.subtitle.takeIf { it.isNotBlank() })
            .distinct().joinToString(" · ").ifBlank { "Cloud" }
    }
    PreferenceRow(icon,displayName(m),tint,detail=detail,divider=!first,selected=picked,enabled=m.available,click=click)
}

@Composable
fun ModelSwitcherDialog(models:List<ModelOption>, currentModelId:String, defaultModel:String,
                        onDismiss:()->Unit, active:ChatItem, onControls:()->Unit,
                        onSettings:()->Unit, onToggleTheme:()->Unit,
                        onSelect:(String,Boolean,String?,Boolean?)->Unit) {
    val focus=LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable(currentModelId) { mutableStateOf(currentModelId) }
    var makeDefault by rememberSaveable { mutableStateOf(false) }
    var tuning by remember { mutableStateOf(false) }
    val selected=models.firstOrNull { it.id==picked }
    val auto=models.firstOrNull { it.id==defaultModel || it.label==defaultModel }
    val effective=if(picked.isBlank()) auto else selected
    val codex=effective?.takeIf { it.id.startsWith("codex/") && it.efforts.isNotEmpty() }
    val same = picked==currentModelId
    var level by remember(codex?.id,codex?.efforts,picked) {
        mutableStateOf(codex?.let { m -> active.effort.takeIf { same && it in m.efforts }
            ?: m.defaultEffort.takeIf { it in m.efforts } ?: m.efforts.first() })
    }
    var fast by remember(codex?.id,codex?.fastAvailable,picked) {
        mutableStateOf(same && active.fast && codex?.fastAvailable==true)
    }
    if(tuning && codex!=null) {
        CodexOptions(codex,active.copy(model=codex.id,effort=level.orEmpty(),fast=fast),{tuning=false}) { effort,speed ->
            level=effort
            fast=speed==true
            tuning=false
        }
    }
    val options=remember(models,picked,defaultModel,query,expanded) {
        modelChoices(models,picked,defaultModel,query,expanded)
    }
    val autoName=shortModelLabel("",models,defaultModel)
    val name=if(picked.isBlank()) "Auto" else selected?.let(::displayName) ?: "another model"
    val valid=picked.isBlank() || selected?.available==true
    PreferencePage("Models",onDismiss,{
        RoundAction(if(DuetIsDark) R.drawable.sky_ic_sun else R.drawable.sky_ic_moon,"Switch theme",onToggleTheme)
        RoundAction(R.drawable.sky_ic_settings2,"Settings",onSettings)
    }) {
        Row(Modifier.fillMaxWidth().background(DuetCard,RoundedCornerShape(17.dp)).padding(horizontal=14.dp)
            .heightIn(min=47.dp),verticalAlignment=Alignment.CenterVertically) {
            Glyph(R.drawable.sky_ic_search,DuetInkSecondary)
            BasicTextField(query,{query=it},Modifier.weight(1f).padding(horizontal=10.dp,vertical=12.dp),
                singleLine=true,textStyle=TextStyle(color=DuetInk,fontFamily=AnthropicSans,fontSize=15.sp),
                cursorBrush=SolidColor(GlassAction),decorationBox={ field ->
                    Box { if(query.isEmpty()) Text("Search models",color=DuetInkSecondary,fontFamily=AnthropicSans,fontSize=14.sp)
                        field() }
                })
            if(query.isNotEmpty()) IconButton({query=""}) { Glyph(R.drawable.sky_ic_x,DuetInkSecondary,18,"Clear search") }
        }
        val scroll=androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(query,picked,expanded) { scroll.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f),state=scroll,contentPadding=PaddingValues(bottom=6.dp)) {
            item {
                if(query.isBlank() && models.size>4) {
                    Section("Choose a model",if(expanded) "Show fewer" else "All models") { expanded=!expanded }
                } else Section("Choose a model",if(active.id.isBlank()) "New chat" else "This chat")
            }
            if(options.isEmpty()) item { Caption("No matching models. Try another name.") }
            itemsIndexed(options,key={_,m->"model:"+m.id}) { i,m ->
                val radius=21.dp
                val top=if(i==0) radius else 0.dp
                val bottom=if(i==options.lastIndex) radius else 0.dp
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(top,top,bottom,bottom)).background(DuetCard)) {
                    Choice(m,autoName,i==0,picked==m.id) {
                        picked=m.id
                        query=""
                        expanded=false
                        focus.clearFocus()
                    }
                }
            }
            item {
                Section("Reply preferences")
                Panel {
                    if(codex!=null) {
                        val caption=if(level=="xhigh") "Extra high" else level.orEmpty().replaceFirstChar { it.uppercase() }
                        PreferenceRow(R.drawable.sky_ic_braincircuit,"Thinking",violet,caption,divider=false) { tuning=true }
                        PreferenceRow(R.drawable.sky_ic_zap,"Speed",DuetAmber,if(fast) "Fast" else "Standard") { tuning=true }
                    }
                    PreferenceRow(R.drawable.sky_ic_chartnoaxescolumn,"Memory & usage",DuetSage,divider=codex!=null,click=onControls)
                }
            }
        }
        Row(Modifier.fillMaxWidth().toggleable(makeDefault,role=Role.Switch,onValueChange={makeDefault=it})
            .heightIn(min=46.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("Use by default for new chats",Modifier.weight(1f),fontFamily=AnthropicSans,color=DuetInk,fontSize=13.sp)
            Switch(makeDefault,null,colors=SwitchDefaults.colors(checkedTrackColor=SkyBlue,checkedThumbColor=Color.White,
                uncheckedTrackColor=DuetBorder,uncheckedThumbColor=DuetInkSecondary,uncheckedBorderColor=Color.Transparent))
        }
        Button({ onSelect(picked,makeDefault,level,if(level!=null) fast else null) },
            Modifier.padding(bottom=10.dp).fillMaxWidth().heightIn(min=50.dp),enabled=valid,
            shape=RoundedCornerShape(18.dp),colors=ButtonDefaults.buttonColors(containerColor=SkyBlue,contentColor=Color.White)) {
            Text(if(valid) "Use $name" else "Choose an available model",fontFamily=AnthropicSans,fontWeight=FontWeight.Bold,
                fontSize=15.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
    }
}
