package com.leafvibe.leafvoice

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LeafGreen = Color(0xFF28734A)
private val LeafBrown = Color(0xFF9A704B)

data class VoiceNote(val file: File, val created: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LeafVoiceScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeafVoiceScreen() {
    val context = LocalContext.current
    var recordings by remember { mutableStateOf(scanRecordings(context.filesDir)) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeFile by remember { mutableStateOf<File?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var message by remember { mutableStateOf("Tes enregistrements restent dans l'espace privé de LeafVoice.") }

    fun stopPlayback() {
        try { player?.stop() } catch (_: Exception) { }
        try { player?.release() } catch (_: Exception) { }
        player = null
        playing = null
    }

    fun startRecording() {
        try {
            val file = File(context.filesDir, "voice_${System.currentTimeMillis()}.m4a")
            val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioEncodingBitRate(128000)
            media.setAudioSamplingRate(44100)
            media.setOutputFile(file.absolutePath)
            media.prepare()
            media.start()
            recorder = media
            activeFile = file
            isRecording = true
            message = "Enregistrement en cours…"
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            isRecording = false
            message = "Impossible de démarrer l'enregistrement : ${e.localizedMessage ?: "erreur audio"}"
        }
    }

    fun stopRecording() {
        val file = activeFile
        try {
            recorder?.stop()
            message = "Enregistrement enregistré."
        } catch (_: Exception) {
            file?.delete()
            message = "Enregistrement trop court ou interrompu : fichier supprimé."
        } finally {
            recorder?.release()
            recorder = null
            activeFile = null
            isRecording = false
            recordings = scanRecordings(context.filesDir)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.stop() } catch (_: Exception) { }
            try { recorder?.release() } catch (_: Exception) { }
            try { player?.release() } catch (_: Exception) { }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else message = "L'autorisation du microphone est nécessaire pour enregistrer."
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = LeafGreen, secondary = LeafBrown)) {
        Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("LeafVoice") }) }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Enregistreur vocal", style = MaterialTheme.typography.headlineSmall)
                Text("Capture tes notes audio et réécoute-les quand tu veux.")
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (isRecording) "● Enregistrement en cours" else "Prêt à enregistrer", style = MaterialTheme.typography.titleMedium)
                        Button(
                            onClick = {
                                if (isRecording) stopRecording()
                                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                                else permission.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) LeafBrown else LeafGreen)
                        ) { Text(if (isRecording) "Arrêter et sauvegarder" else "Démarrer un enregistrement") }
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Mes enregistrements", style = MaterialTheme.typography.titleMedium)
                    Text("${recordings.size} audio(s)", style = MaterialTheme.typography.bodySmall)
                }
                if (recordings.isEmpty()) Text("Aucun enregistrement pour le moment.")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recordings, key = { it.file.name }) { note ->
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(note.file.nameWithoutExtension, style = MaterialTheme.typography.titleSmall)
                                Text(SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault()).format(Date(note.created)), style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        stopPlayback()
                                        try {
                                            val mp = MediaPlayer()
                                            mp.setDataSource(note.file.absolutePath)
                                            mp.setOnCompletionListener { it.release(); player = null; playing = null }
                                            mp.prepare()
                                            mp.start()
                                            player = mp
                                            playing = note.file.name
                                        } catch (e: Exception) { message = "Lecture impossible : ${e.localizedMessage}" }
                                    }) { Text(if (playing == note.file.name) "Lecture…" else "Écouter") }
                                    TextButton(onClick = {
                                        if (playing == note.file.name) stopPlayback()
                                        note.file.delete()
                                        recordings = scanRecordings(context.filesDir)
                                    }) { Text("Supprimer") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun scanRecordings(directory: File): List<VoiceNote> =
    directory.listFiles { file -> file.isFile && file.name.startsWith("voice_") && file.extension == "m4a" }
        ?.map { VoiceNote(it, it.lastModified()) }
        ?.sortedByDescending { it.created }
        ?: emptyList()
