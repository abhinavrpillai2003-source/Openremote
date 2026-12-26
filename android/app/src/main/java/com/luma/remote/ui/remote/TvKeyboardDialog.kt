package com.luma.remote.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luma.remote.R
import com.luma.remote.RemoteViewModel
import com.luma.remote.protocol.*
import com.luma.remote.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Android key codes, so letters arrive like presses on a physical keyboard.
private fun typingKeyCode(c:Char):Int?=when(c) {
    in 'a'..'z' -> 29+(c-'a')
    in '0'..'9' -> 7+(c-'0')
    ' ' -> 62; ',' -> 55; '.' -> 56; '-' -> 69; '=' -> 70; ';' -> 74; '\'' -> 75
    '/' -> 76; '@' -> 77; '+' -> 81; '#' -> 18; '*' -> 17
    else -> null
}

@Composable internal fun TvKeyboardDialog(vm:RemoteViewModel,onDismiss:()->Unit) {
    val strings=LocalContext.current.resources
    val state by vm.remote.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val ime=state.ime
    val live=ime.active && ime.mode==TvImeMode.LIVE
    // Text and composition are deliberately excluded from saveable state and preferences.
    var value by remember(ime.session) { mutableStateOf(
        ime.value?.takeIf {live || ime.mode==TvImeMode.CONFLICT || ime.clientRevision>0}
            ?.let { TextFieldValue(it.text,TextRange(it.start,it.end)) } ?: TextFieldValue()) }
    var localRevision by remember(ime.session) { mutableLongStateOf(0) }
    var editorBasis by remember(ime.session) { mutableLongStateOf(ime.externalVersion) }
    var privateInput by remember(ime.session) { mutableStateOf(!live) }
    var customKeyboard by rememberSaveable(ime.session) { mutableStateOf(false) }
    var shifted by remember(ime.session) { mutableStateOf(false) }
    var symbols by remember(ime.session) { mutableStateOf(false) }
    var typeLive by rememberSaveable { mutableStateOf(true) }
    val canKeyType=!live && selected?.platform==Platform.ANDROID_TV && ime.mode!=TvImeMode.CONFLICT
    val keyMode=canKeyType && typeLive
    val typingLock=remember { Mutex() }
    val effectivePrivate=ime.mode==TvImeMode.PRIVATE || (!keyMode && privateInput)
    val focus=remember(ime.session,editorBasis) { FocusRequester() }
    val scope=rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var entering by remember(ime.session) { mutableStateOf(false) }
    var feedback by remember(ime.session) { mutableStateOf<String?>(null) }
    var hadField by remember { mutableStateOf(ime.active) }
    val close={vm.closeKeyboard(ime.session);onDismiss()}
    LaunchedEffect(live) {if(!live)privateInput=true}
    DisposableEffect(ime.session) { val session=ime.session;onDispose {vm.closeKeyboard(session)} }
    LaunchedEffect(ime.revision,ime.session) {
        if(hadField && !ime.active) { onDismiss();return@LaunchedEffect }
        if(ime.active)hadField=true
        if(live && ime.clientRevision>=localRevision)ime.value?.let { remote ->
            val externalChange=editorBasis!=ime.externalVersion
            editorBasis=ime.externalVersion
            if(externalChange || remote.text!=value.text || remote.start!=value.selection.start || remote.end!=value.selection.end) {
                value=TextFieldValue(remote.text,TextRange(remote.start,remote.end),if(!externalChange && remote.text==value.text)value.composition else null)
            }
        }
    }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false,securePolicy=SecureFlagPolicy.SecureOn)) {
        val keyboard=LocalSoftwareKeyboardController.current
        fun sendManual() {
            if(value.text.isEmpty() || value.text.length>1000 || sending)return
            val submitted=value.text;val session=ime.session
            sending=true;feedback=null
            scope.launch {
                try {
                    feedback=if(vm.text(submitted,session))strings.getString(R.string.ui_sent_to_tv_use_its_ok_or_search_action_to_submit)
                        else strings.getString(R.string.ui_could_not_send_text_check_the_connection_and_select_a_tv_text_fie)
                } finally {sending=false}
            }
        }
        fun enter() {
            if(keyMode) { scope.launch { typingLock.withLock { if(!vm.typeKey(66))feedback="Could not reach the TV" } };return }
            if(entering)return
            val session=ime.session;val basis=editorBasis
            val commit=value.composition!=null
            if(commit)value=value.copy(composition=null)
            val committed=value
            val revision=if(commit)++localRevision else localRevision
            entering=true
            scope.launch {
                try {
                    if(commit && !vm.keyboardEdit(session,TvImeValue(committed.text,committed.selection.start,committed.selection.end),false,revision,basis))return@launch
                    if(!vm.keyboardEnter(session,revision))feedback=strings.getString(R.string.ui_ime_enter_unavailable)
                } finally {entering=false}
            }
        }
        LaunchedEffect(ime.session,editorBasis,customKeyboard) {
            delay(150)
            focus.requestFocus()
            if(customKeyboard)keyboard?.hide() else keyboard?.show()
        }
        fun applyEditedText(next:TextFieldValue) {
            val previous=value.text
            value=next;feedback=null
            if(keyMode) {
                val common=previous.commonPrefixWith(next.text).length
                val deletes=previous.length-common
                val added=next.text.substring(common)
                val session=ime.session
                scope.launch { typingLock.withLock {
                    var ok=true
                    repeat(deletes) { ok=vm.typeKey(67) && ok }
                    added.forEach { c ->
                        val code=typingKeyCode(c)
                        ok=(if(code!=null)vm.typeKey(code) else vm.text(c.toString(),session)) && ok
                    }
                    if(!ok)feedback="Could not type on the TV"
                } }
            }
            if(live) {
                val revision=++localRevision
                val session=ime.session;val basis=editorBasis
                scope.launch { vm.keyboardEdit(session,TvImeValue(next.text,next.selection.start,next.selection.end),next.composition!=null,revision,basis) }
            }
        }
        fun insertKey(text:String) {
            val start=value.selection.min.coerceIn(0,value.text.length)
            val end=value.selection.max.coerceIn(start,value.text.length)
            val updated=value.text.replaceRange(start,end,text)
            val cursor=start+text.length
            applyEditedText(TextFieldValue(updated,TextRange(cursor)))
        }
        fun deleteKey() {
            val start=value.selection.min.coerceIn(0,value.text.length)
            val end=value.selection.max.coerceIn(start,value.text.length)
            if(start!=end) applyEditedText(TextFieldValue(value.text.removeRange(start,end),TextRange(start)))
            else if(start>0)applyEditedText(TextFieldValue(value.text.removeRange(start-1,start),TextRange(start-1)))
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp),contentAlignment=Alignment.BottomCenter) {
            Surface(Modifier.widthIn(max=560.dp).fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=Panel) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text(strings.getString(R.string.ui_tv_keyboard),Modifier.weight(1f),fontSize=18.sp)
                        IconButton(onClick=close) {Icon(Icons.Outlined.Close,strings.getString(R.string.ui_close_tv_keyboard))}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text(strings.getString(R.string.ui_use_built_in_keyboard),Modifier.weight(1f),fontSize=13.sp)
                        Switch(customKeyboard,{customKeyboard=it},enabled=true)
                    }
                    if(canKeyType)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("Type live",Modifier.weight(1f),fontSize=13.sp)
                        Switch(typeLive,{typeLive=it;value=TextFieldValue();feedback=null})
                    }
                    Text(if(keyMode)"Live typing: each letter goes to the TV" else strings.getString(when {
                        ime.mode==TvImeMode.CONFLICT -> R.string.ui_ime_conflict
                        ime.mode==TvImeMode.PRIVATE -> R.string.ui_ime_private_field
                        live && ime.pending -> R.string.ui_ime_waiting
                        live -> R.string.ui_ime_live
                        else -> R.string.ui_ime_manual
                    }),fontSize=12.sp,color=Muted)
                    if(!live && !keyMode && ime.mode==TvImeMode.MANUAL && ime.clientRevision==0L)ime.value?.let { readback ->
                        Text(strings.getString(R.string.ui_ime_current_tv_field),fontSize=11.sp,color=Muted)
                        Text(readback.text,fontSize=12.sp,color=Muted,maxLines=3)
                    }
                    val renderedValue=value
                    val renderedBasis=editorBasis
                    val renderedSession=ime.session
                    // Restart only for a new field or an unsolicited TV change, never our own ACK.
                    key(renderedSession,renderedBasis) {
                    OutlinedTextField(renderedValue,{ next ->
                        val staleDecoration=renderedBasis!=editorBasis && next.text==renderedValue.text
                        if(next!=renderedValue && !staleDecoration && next.text.length<=(if(live)4096 else 1000)) {
                            applyEditedText(next)
                        }
                    },modifier=Modifier.fillMaxWidth().focusRequester(focus),label={Text(strings.getString(R.string.ui_text))},singleLine=true,readOnly=customKeyboard,
                        visualTransformation=if(!live && effectivePrivate)PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions=KeyboardOptions(autoCorrectEnabled=!keyMode && (live || !effectivePrivate),keyboardType=if(!live && effectivePrivate)KeyboardType.Password else KeyboardType.Text,imeAction=if(live || keyMode)ImeAction.Go else ImeAction.Send),
                        keyboardActions=KeyboardActions(onGo={enter()},onSend={if(live || keyMode)enter() else sendManual()}),
                        trailingIcon=if(!live && !keyMode){{IconButton(onClick=::sendManual,enabled=value.text.isNotEmpty() && value.text.length<=1000 && !sending && state.phase==Phase.READY) {Icon(Icons.Outlined.Send,strings.getString(R.string.ui_send_text_to_tv))}}} else null)
                    }
                    if(customKeyboard) {
                        val rows=if(symbols) listOf(
                            listOf("1","2","3","4","5","6","7","8","9","0"),
                            listOf("@","#","$","%","&","-","+","(",")","/"),
                            listOf("*","\"","'",":",";","!","?",",",".")
                        ) else listOf(
                            listOf("q","w","e","r","t","y","u","i","o","p"),
                            listOf("a","s","d","f","g","h","j","k","l"),
                            listOf("z","x","c","v","b","n","m")
                        )
                        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            rows.forEach { row -> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                row.forEach { key -> Button(onClick={insertKey(if(shifted && !symbols)key.uppercase() else key);if(shifted)shifted=false},modifier=Modifier.weight(1f).height(42.dp),contentPadding=PaddingValues(0.dp)) { Text(if(shifted && !symbols)key.uppercase() else key,fontSize=14.sp) }
                            } }
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                Button(onClick={symbols=!symbols;shifted=false},modifier=Modifier.weight(1.3f).height(42.dp),contentPadding=PaddingValues(0.dp)) { Text(if(symbols)"ABC" else "?123",fontSize=12.sp) }
                                if(!symbols)Button(onClick={shifted=!shifted},modifier=Modifier.weight(1f).height(42.dp),contentPadding=PaddingValues(0.dp)) { Text("⇧") }
                                Button(onClick=::deleteKey,modifier=Modifier.weight(1.2f).height(42.dp),contentPadding=PaddingValues(0.dp)) { Text("⌫") }
                                Button(onClick={insertKey(" ")},modifier=Modifier.weight(3f).height(42.dp),contentPadding=PaddingValues(0.dp)) { Text("Space",fontSize=12.sp) }
                                Button(onClick={if(live || keyMode)enter() else sendManual()},modifier=Modifier.weight(1.4f).height(42.dp),contentPadding=PaddingValues(0.dp),enabled=!sending && !entering) { Text(if(live || keyMode)"Enter" else "Send",fontSize=12.sp) }
                            }
                        }
                    }
                    if(sending || ime.pending)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(feedback!=null)Text(feedback!!,fontSize=12.sp)
                    if(live)Text(strings.getString(R.string.ui_ime_selection_help),fontSize=11.sp,color=Muted)
                    else if(!keyMode)Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(strings.getString(R.string.ui_ime_private_input),Modifier.weight(1f),fontSize=13.sp)
                        Switch(effectivePrivate,{privateInput=it},enabled=ime.mode!=TvImeMode.PRIVATE)
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={
                            if(keyMode) { applyEditedText(TextFieldValue());return@TextButton }
                            value=TextFieldValue();feedback=null
                            if(live) {val revision=++localRevision;val session=ime.session;val basis=editorBasis;scope.launch {vm.keyboardEdit(session,TvImeValue(""),false,revision,basis)}}
                        },enabled=value.text.isNotEmpty() && !sending) {Text(strings.getString(R.string.ui_clear_text))}
                        if(selected?.platform==Platform.ANDROID_TV && live)TextButton(onClick=::enter,enabled=!entering && state.phase==Phase.READY) {Text(strings.getString(R.string.ui_ime_enter))}
                    }
                }
            }
        }
    }
}
