package lol.bestai.rjnish.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import lol.bestai.rjnish.data.BridgeLink

@Composable
fun PairScreen(done:()->Unit) {
    val scope=rememberCoroutineScope()
    val context=LocalContext.current.applicationContext
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var peer by remember { mutableStateOf<BridgeLink.Peer?>(null) }
    Column(Modifier.fillMaxSize().background(DuetCanvas).systemBarsPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        SkyArt(Modifier.fillMaxWidth().aspectRatio(2.2f).then(Modifier))
        Text("SkyBridge",fontFamily=RjnishEditorialDisplay,fontSize=38.sp,fontWeight=FontWeight.Bold,color=DuetInk)
        Text("Connect your Linux computer",fontWeight=FontWeight.Bold,fontSize=20.sp,color=DuetInk)
        Text("Join the same Wi-Fi. On your computer run ./setup.sh, then enter the address it shows.",color=DuetInkSecondary)
        OutlinedTextField(address,{ address=it.filter { ch -> ch.isDigit() || ch=='.' }.take(15); peer=null; code=""; error="" },
            label={Text("Computer address")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        peer?.let {
            Text("Check that these groups match the ones on your computer. Only then enter its temporary code.",color=DuetInk)
            Text(it.fingerprint,fontWeight=FontWeight.Bold,color=GlassAction,fontSize=18.sp)
            OutlinedTextField(code,{ code=it.filter(Char::isDigit).take(8) },label={Text("8-digit pairing code")},
                visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        }
        if(error.isNotEmpty()) Text(error,color=DuetDanger)
        Button(onClick={
            val target=peer
            val host=address
            val pin=code
            error=""
            busy=true
            scope.launch {
                try {
                    if(target==null) peer=withContext(Dispatchers.IO) { BridgeLink.inspect(host) }
                    else {
                        withContext(Dispatchers.IO) { BridgeLink.pair(context,target,pin) }
                        done()
                    }
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) {
                    code=""
                    error=if(target==null) "Check the address, Wi-Fi and computer firewall." else "Pairing failed. Check the code or run ./setup.sh --pair again."
                } finally { busy=false }
            }
        },enabled=!busy && address.isNotBlank() && (peer==null || code.length==8),
            modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),shape=RoundedCornerShape(18.dp),
            colors=ButtonDefaults.buttonColors(containerColor=SkyBlue,contentColor=androidx.compose.ui.graphics.Color.White)) {
            Text(if(busy) "Connecting…" else if(peer==null) "Find computer" else "Codes match · Pair phone")
        }
        Text("Pair only with your own computer. A paired phone can run assistants and open files there.",color=DuetInkSecondary)
    }
}
