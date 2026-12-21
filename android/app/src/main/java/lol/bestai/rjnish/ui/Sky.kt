package lol.bestai.rjnish.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import lol.bestai.rjnish.R
import java.time.LocalTime

internal val SkyBlue = Color(0xFF3858C8)

@Composable
internal fun SkyBloom(tint: Color, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.sky_bloom), null, Modifier.fillMaxSize(), tint = tint)
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.fillMaxSize()) {
                listOf(.41f,.61f).forEach { x ->
                    drawOval(dotContrastInk(tint),
                        androidx.compose.ui.geometry.Offset(size.width * (x-.043f), size.height*.415f),
                        androidx.compose.ui.geometry.Size(size.width*.086f,size.height*.18f))
                }
            }
        }
    }
}

@Composable
internal fun SkyArt(modifier: Modifier) {
    Image(painterResource(if (DuetIsDark) R.drawable.sky_night else R.drawable.sky_day),
        null, modifier, contentScale = ContentScale.FillBounds)
}

@Composable
internal fun SkyHero(accent: Color, emoji: String, profile: () -> Unit,
                     theme: () -> Unit, downloads: () -> Unit) {
    val ink = if (DuetIsDark) Color(0xFFFFF5EC) else Color(0xFF142752)
    val glass = if (DuetIsDark) Color(0xFF344578) else Color(0xFFEAF3FF)
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "Good morning,"
        in 12..16 -> "Good afternoon,"
        else -> "Good evening,"
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth.value.coerceAtMost(430f)
        val h = (w*.59f).coerceIn(194f,250f)
        SkyArt(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
            listOf(if(DuetIsDark) Color(0xD932406B) else Color(0xC9DAEFFF),Color.Transparent))))
        Column(Modifier.fillMaxWidth().statusBarsPadding().height(h.dp).padding(horizontal=18.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClick=profile), verticalAlignment=Alignment.CenterVertically) {
                    DotPlushMascot(accent,emoji,34.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("rjnish",fontSize=19.sp, fontWeight=FontWeight.Bold, fontFamily=AnthropicSans,
                        color=ink, letterSpacing=(-1).sp, maxLines=1)
                }
                IconButton(theme,Modifier.size(48.dp)) {
                    Box(Modifier.size(36.dp).background(glass,CircleShape),contentAlignment=Alignment.Center) {
                    Icon(painterResource(if (DuetIsDark) R.drawable.sky_ic_sun else R.drawable.sky_ic_moon),
                        "Switch day and night", tint=ink, modifier=Modifier.size(21.dp))
                    }
                }
                Spacer(Modifier.width(1.dp))
                IconButton(downloads,Modifier.size(48.dp)) {
                    Box(Modifier.size(36.dp).background(glass,CircleShape),contentAlignment=Alignment.Center) {
                    Icon(painterResource(R.drawable.sky_ic_folderopen),"Downloads",tint=ink,modifier=Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(1.dp))
                IconButton(profile,Modifier.size(48.dp)) {
                    Box(Modifier.size(36.dp).background(glass,CircleShape),contentAlignment=Alignment.Center) {
                    Text("R",color=ink,fontFamily=AnthropicSans,fontWeight=FontWeight.Bold)
                    }
                }
            }
            val titleSize = (w * (if (IsEditorialFont) .080f else .070f)).sp
            Text(greeting,Modifier.padding(top=5.dp,start=3.dp),fontFamily=RjnishEditorialDisplay,
                fontSize=titleSize,lineHeight=titleSize,fontWeight=FontWeight.Bold,letterSpacing=(-1.2).sp,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("there.",Modifier.padding(start=4.dp),fontFamily=RjnishEditorialDisplay,
                fontSize=titleSize,lineHeight=titleSize,letterSpacing=(-1.3).sp,fontWeight=FontWeight.Bold,
                color=if(DuetIsDark) ink else Color(0xFF294481),maxLines=1)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp)
            .background(DuetCanvas,RoundedCornerShape(topStart=28.dp,topEnd=28.dp)))
    }
}

@Composable
internal fun SkyComposer(draft:String, update:(String)->Unit, label:String, busy:Boolean,
                         model:()->Unit, attach:()->Unit, voice:()->Unit, send:()->Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=6.dp),
        color=DuetCard, shape=RoundedCornerShape(26.dp), border=BorderStroke(1.dp,DuetBorder),
        shadowElevation=3.dp) {
        Row(Modifier.padding(5.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(attach,Modifier.size(42.dp),enabled=!busy) {
                Icon(painterResource(R.drawable.sky_ic_plus),"Attach files",tint=DuetInk)
            }
            BasicTextField(draft,update,Modifier.weight(1f).padding(vertical=6.dp),
                enabled=!busy,maxLines=4,cursorBrush=SolidColor(GlassAction),
                textStyle=TextStyle(color=DuetInk,fontFamily=AnthropicSans,fontSize=16.sp,lineHeight=21.sp),
                decorationBox={ field ->
                    Box {
                        if(draft.isEmpty()) Text("Ask rjnish anything…",color=DuetInkSecondary,
                            fontFamily=AnthropicSans,fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        field()
                    }
                })
            IconButton(model,enabled=!busy) {
                Icon(painterResource(R.drawable.sky_ic_slidershorizontal),"Choose model, " + label,tint=DuetInkSecondary)
            }
                IconButton(if (draft.isBlank()) voice else send,
                    Modifier.size(44.dp).background(SkyBlue,CircleShape),enabled=!busy) {
                    if(busy) CircularProgressIndicator(Modifier.size(20.dp),color=Color.White,strokeWidth=2.dp)
                    else if(draft.isBlank()) Icon(painterResource(R.drawable.sky_ic_audiolines),"Voice input",tint=Color.White)
                    else Icon(painterResource(R.drawable.sky_ic_arrowup),"Send",tint=Color.White)
                }
        }
    }
}

@Composable
internal fun SkyOptions(items:List<String>, current:Int, select:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=9.dp).background(DuetSurfaceMuted,CircleShape).padding(4.dp)) {
        items.forEachIndexed { i,t ->
            Surface(onClick={ select(i) },shape=CircleShape,modifier=Modifier.weight(1f),
                color=if(i==current) SkyBlue else Color.Transparent) {
                Box(Modifier.heightIn(min=38.dp),contentAlignment=Alignment.Center) {
                    Text(t,color=if(i==current) Color.White else DuetInkSecondary,
                        fontFamily=AnthropicSans,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SkyVoiceReview(text: String, retry: () -> Unit, use: () -> Unit, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest=dismiss, containerColor=DuetCanvas,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal=24.dp,vertical=16.dp), horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(20.dp)) {
            SkyBloom(SkyBlue,Modifier.size(88.dp))
            Text("Voice input",fontFamily=AnthropicSans,fontSize=13.sp,color=GlassAction)
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                listOf(9,14,22,11,8,16,38,51,32,12,18,36,48,27,14,22,32,16,8).forEach { h ->
                    Box(Modifier.size(4.dp,h.dp).background(GlassAction,CircleShape))
                }
            }
            Text("“$text”",fontFamily=RjnishEditorialDisplay,fontSize=26.sp,lineHeight=32.sp,color=DuetInk,
                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                IconButton(dismiss) { Icon(Icons.Outlined.Close,"Discard",tint=DuetInk) }
                OutlinedButton(retry, Modifier.weight(1f)) { Text("Retry") }
                Button(use,Modifier.weight(1.25f)) { Text("Use text") }
            }
        }
    }
}

@Composable
internal fun SkyDock(tab:String, working:Boolean, select:(String)->Unit) {
    val destinations = listOf("DOTS","CHATS","ACTIVITY","TOOLS","PROFILE")
    val labels = listOf("Home","Chats","Activity","Tools","Profile")
    val glyphs = listOf(R.drawable.sky_ic_house, R.drawable.sky_ic_messagecircle, R.drawable.sky_ic_activity, R.drawable.sky_ic_layoutgrid, R.drawable.sky_ic_circleuserround)
    Surface(Modifier.padding(start=15.dp,end=15.dp,top=6.dp,bottom=12.dp).fillMaxWidth(),
        color=DuetCard,shape=CircleShape,
        border=BorderStroke(1.dp,DuetBorder),shadowElevation=3.dp) {
        BoxWithConstraints(Modifier.height(58.dp).padding(horizontal=7.dp,vertical=5.dp)) {
            val slot = maxWidth/5
            val x by animateDpAsState(slot*destinations.indexOf(tab).coerceAtLeast(0), label="dock")
            Box(Modifier.offset(x=x).width(slot).fillMaxHeight().padding(horizontal=5.dp,vertical=3.dp).background(DuetActivePill,CircleShape))
            Row(Modifier.fillMaxSize()) {
                destinations.forEachIndexed { i,d ->
                    val active = tab==d
                    Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).semantics { contentDescription=labels[i] }
                        .selectable(active,role=Role.Tab,onClick={select(d)}),contentAlignment=Alignment.Center) {
                        Icon(painterResource(glyphs[i]),null,Modifier.size(24.dp),
                            tint=if(active) GlassAction else DuetInkSecondary)
                        if(i==2 && working) Box(Modifier.offset(12.dp,9.dp).size(8.dp).background(Color(0xFFFF8656),CircleShape))
                    }
                }
            }
        }
    }
}
