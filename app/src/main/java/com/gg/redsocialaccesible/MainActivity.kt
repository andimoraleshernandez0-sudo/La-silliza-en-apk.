package com.gg.redsocialaccesible

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val servidores = listOf(
        "https://red-social-jieshuo-accesible.vercel.app",
        "https://red-social-jieshuo-r01-accesible.vercel.app",
        "https://red-social-jieshuo-r02-accesible.vercel.app",
        "https://red-social-jieshuo-r03-accesible.vercel.app",
        "https://red-social-jieshuo-r04-accesible.vercel.app",
        "https://red-social-jieshuo-r05-accesible.vercel.app",
        "https://red-social-jieshuo-r06-accesible.vercel.app",
        "https://red-social-jieshuo-r07-accesible.vercel.app",
        "https://red-social-jieshuo-r08-accesible.vercel.app",
        "https://red-social-jieshuo-r09-accesible.vercel.app",
        "https://red-social-jieshuo-r10-accesible.vercel.app",
        "https://red-social-jieshuo-r11-accesible.vercel.app"
    )
    private val prefs by lazy { getSharedPreferences("red_social", Context.MODE_PRIVATE) }
    private var token: String = ""
    private var miNombre: String = ""
    private var servidorActual = 0
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var estado: TextView
    private var chatAbierto: JSONObject? = null
    private var ultimoId = ""
    private var grabadora: MediaRecorder? = null
    private var archivoGrabacion: File? = null
    private var inicioGrabacion = 0L
    private var reproductor: MediaPlayer? = null

    data class Respuesta(val codigo: Int, val json: JSONObject?, val error: String?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = prefs.getString("token", "") ?: ""
        miNombre = prefs.getString("name", "") ?: ""
        servidorActual = prefs.getInt("lastSrv", 0).coerceIn(0, servidores.size - 1)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (token.isEmpty()) pantallaAcceso(false) else pantallaChats()
    }

    private fun raiz(titulo: String): LinearLayout {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        l.addView(TextView(this).apply { text = titulo; textSize = 24f })
        estado = TextView(this).apply {
            textSize = 17f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        l.addView(estado)
        setContentView(ScrollView(this).apply { addView(l) })
        return l
    }

    private fun decir(t: String) { runOnUiThread { estado.text = t } }

    private fun boton(l: LinearLayout, texto: String, accion: () -> Unit): Button {
        val b = Button(this).apply {
            text = texto; textSize = 19f; minHeight = 130
            setOnClickListener { accion() }
        }
        l.addView(b)
        return b
    }

    private fun campo(l: LinearLayout, pista: String, clave: Boolean = false): EditText {
        val e = EditText(this).apply {
            hint = pista; textSize = 18f; minHeight = 120
            if (clave) inputType = 129
        }
        l.addView(e)
        return e
    }

    private fun api(metodo: String, ruta: String, cuerpo: Map<String, String>? = null, cb: (Respuesta) -> Unit) {
        thread {
            var respuesta = Respuesta(0, null, "No se pudo conectar con el servidor.")
            for (i in servidores.indices) {
                val idx = (servidorActual + i) % servidores.size
                try {
                    val con = URL(servidores[idx] + ruta).openConnection() as HttpURLConnection
                    con.requestMethod = metodo
                    con.connectTimeout = 4000
                    con.readTimeout = 12000
                    con.setRequestProperty("Content-Type", "application/json")
                    if (token.isNotEmpty()) con.setRequestProperty("Authorization", "Bearer $token")
                    if (cuerpo != null) {
                        con.doOutput = true
                        val obj = JSONObject()
                        cuerpo.forEach { (k, v) -> obj.put(k, v) }
                        con.outputStream.use { it.write(obj.toString().toByteArray(Charsets.UTF_8)) }
                    }
                    val codigo = con.responseCode
                    val flujo = if (codigo >= 400) con.errorStream else con.inputStream
                    val texto = flujo?.bufferedReader()?.use { it.readText() } ?: ""
                    if (codigo < 500) {
                        servidorActual = idx
                        prefs.edit().putInt("lastSrv", idx).apply()
                        respuesta = try {
                            Respuesta(codigo, JSONObject(texto), null)
                        } catch (e: Exception) {
                            Respuesta(codigo, null, "Respuesta no válida del servidor (código $codigo).")
                        }
                        break
                    }
                } catch (e: Exception) {
                    // probar siguiente servidor
                }
            }
            handler.post { cb(respuesta) }
        }
    }

    private fun errorDe(r: Respuesta): String {
        if (r.error != null) return r.error
        val e = r.json?.opt("error")
        return if (e is JSONObject) "Error del servidor: $e" else (r.json?.optString("error", "Error desconocido") ?: "Error desconocido")
    }

    private fun pantallaAcceso(registro: Boolean) {
        val l = raiz(if (registro) "Red Social Accesible. Crear cuenta" else "Red Social Accesible. Iniciar sesión")
        decir("Versión 1.0. Escribe tu nombre de usuario y tu contraseña.")
        val nombre = campo(l, "Nombre de usuario")
        val clave = campo(l, "Contraseña", true)
        boton(l, if (registro) "Registrarme" else "Entrar") {
            val ruta = if (registro) "/api/register" else "/api/login"
            decir("Conectando, espera.")
            api("POST", ruta, mapOf("name" to nombre.text.toString(), "password" to clave.text.toString())) { r ->
                if (r.json?.optBoolean("ok") == true) {
                    token = r.json.optString("token")
                    miNombre = r.json.optString("name")
                    prefs.edit().putString("token", token).putString("name", miNombre).apply()
                    pantallaChats()
                } else decir(errorDe(r))
            }
        }
        boton(l, if (registro) "Ya tengo cuenta" else "Crear cuenta nueva") { pantallaAcceso(!registro) }
    }

    private fun pantallaChats() {
        chatAbierto = null
        val l = raiz("Mis chats, $miNombre")
        decir("Cargando tus chats.")
        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        l.addView(lista)
        boton(l, "Avisos del administrador") { pantallaAvisos() }
        boton(l, "Nuevo grupo") { pantallaNuevoGrupo() }
        boton(l, "Personas, buscar y escribir en privado") { pantallaPersonas("") }
        boton(l, "Ver y buscar grupos públicos") { pantallaGruposPublicos("") }
        boton(l, "Unirme con un código de invitación") { pantallaCodigo() }
        boton(l, "Actualizar lista") { pantallaChats() }
        boton(l, "Cerrar sesión") {
            token = ""
            prefs.edit().remove("token").apply()
            pantallaAcceso(false)
        }
        api("GET", "/api/rooms?action=list&seen=" + Uri.encode(prefs.getString("seen", ""))) { r ->
            if (r.json?.optBoolean("ok") != true) { decir(errorDe(r)); return@api }
            val chats = r.json.optJSONArray("chats")
            var total = 0
            if (chats != null) {
                for (i in 0 until chats.length()) {
                    val c = chats.getJSONObject(i)
                    val tipo = c.optString("type")
                    var titulo = c.optString("name")
                    if (tipo == "dm") {
                        val miembros = c.optJSONArray("members")
                        if (miembros != null) {
                            for (j in 0 until miembros.length()) {
                                val m = miembros.getString(j)
                                if (!m.equals(miNombre, true)) titulo = m
                            }
                        }
                        if (titulo.isEmpty()) titulo = "Chat privado"
                    }
                    var etiqueta = if (tipo == "dm") "Chat con $titulo" else titulo
                    val sinLeer = c.optInt("unread")
                    if (sinLeer > 0) etiqueta += ", $sinLeer sin leer"
                    val ultimo = c.optJSONObject("last")
                    if (ultimo != null) {
                        var quien = ultimo.optString("name")
                        if (quien == miNombre) quien = "Tú"
                        etiqueta += ". $quien: " + ultimo.optString("text").take(40)
                    }
                    val id = c.optString("id")
                    boton(lista, etiqueta) { pantallaChat(id, titulo, tipo) }
                    total++
                }
            }
            decir("Tienes $total chats. Toca uno para abrirlo, o usa las opciones de abajo.")
        }
    }

    private fun pantallaChat(id: String, titulo: String, tipo: String) {
        ultimoId = ""
        chatAbierto = JSONObject().put("id", id).put("title", titulo).put("type", tipo)
        val l = raiz(titulo)
        decir("Cargando mensajes.")
        val mensajes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        l.addView(mensajes)
        val campoMensaje = campo(l, "Escribe tu mensaje")
        boton(l, "Enviar mensaje") {
            val texto = campoMensaje.text.toString()
            if (texto.isEmpty()) { decir("Escribe un mensaje primero."); return@boton }
            campoMensaje.setText("")
            api("POST", "/api/send", mapOf("room" to id, "text" to texto)) { r ->
                if (r.json?.optBoolean("ok") == true) cargarMensajes(id, mensajes, true)
                else { decir(errorDe(r)); campoMensaje.setText(texto) }
            }
        }
        val botonGrabar = boton(l, "Grabar mensaje de voz") {}
        botonGrabar.setOnClickListener {
            if (grabadora != null) {
                detenerGrabacion(id, mensajes, botonGrabar)
            } else {
                iniciarGrabacion(botonGrabar)
            }
        }
        boton(l, "Actualizar mensajes ahora") { cargarMensajes(id, mensajes, true) }
        boton(l, "Volver a mis chats") { pantallaChats() }
        cargarMensajes(id, mensajes, false)
        // Actualización automática cada 4 segundos mientras el chat siga abierto
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (chatAbierto?.optString("id") == id) {
                    cargarMensajes(id, mensajes, false)
                    handler.postDelayed(this, 4000)
                }
            }
        }, 4000)
    }

    private fun cargarMensajes(id: String, mensajes: LinearLayout, anunciar: Boolean) {
        api("GET", "/api/poll?nafter=&room=$id&after=" + Uri.encode(ultimoId)) { r ->
            if (chatAbierto?.optString("id") != id) return@api
            if (r.json?.optBoolean("ok") != true) {
                if (anunciar) decir(errorDe(r))
                return@api
            }
            val arr = r.json.optJSONArray("messages")
            var nuevos = 0
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val clase = m.optString("kind", "text")
                    val nombre = m.optString("name")
                    val linea = when (clase) {
                        "system" -> "— " + m.optString("text")
                        "audio" -> "$nombre: mensaje de voz de ${m.optInt("secs")} segundos. Toca para escuchar."
                        else -> "$nombre: " + m.optString("text")
                    }
                    if (clase == "audio") {
                        val mid = m.optString("id")
                        boton(mensajes, linea) { reproducirAudio(id, mid) }
                    } else {
                        mensajes.addView(TextView(this).apply { text = linea; textSize = 18f; setPadding(0, 10, 0, 10) })
                    }
                    nuevos++
                }
            }
            ultimoId = r.json.optString("lastMessageId", ultimoId)
            if (nuevos > 0 && anunciar) decir("Mensajes actualizados.")
            if (ultimoId.isEmpty() && nuevos == 0) decir("Todavía no hay mensajes. Escribe el primero.")
        }
    }

    private fun iniciarGrabacion(botonGrabar: Button) {
        try {
            archivoGrabacion = File(cacheDir, "rec_${System.currentTimeMillis()}.m4a")
            grabadora = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setOutputFile(archivoGrabacion!!.absolutePath)
                prepare(); start()
            }
            inicioGrabacion = System.currentTimeMillis()
            botonGrabar.text = "Detener y enviar mensaje de voz"
            decir("Grabando. Toca de nuevo para enviar.")
        } catch (e: Exception) {
            grabadora = null
            decir("No se pudo grabar. Revisa que la aplicación tenga permiso de micrófono.")
        }
    }

    private fun detenerGrabacion(id: String, mensajes: LinearLayout, botonGrabar: Button) {
        val segundos = maxOf(1, ((System.currentTimeMillis() - inicioGrabacion) / 1000).toInt())
        try { grabadora?.stop() } catch (e: Exception) {}
        grabadora?.release(); grabadora = null
        botonGrabar.text = "Grabar mensaje de voz"
        val archivo = archivoGrabacion ?: return
        decir("Enviando mensaje de voz.")
        thread {
            val base64 = try {
                Base64.encodeToString(archivo.readBytes(), Base64.NO_WRAP)
            } catch (e: Exception) { null }
            handler.post {
                if (base64 == null) { decir("No se pudo leer la grabación."); return@post }
                api("POST", "/api/send", mapOf("room" to id, "audio" to base64, "secs" to segundos.toString())) { r ->
                    archivo.delete()
                    if (r.json?.optBoolean("ok") == true) {
                        decir("Mensaje de voz enviado.")
                        cargarMensajes(id, mensajes, false)
                    } else decir(errorDe(r))
                }
            }
        }
    }

    private fun reproducirAudio(room: String, mid: String) {
        decir("Descargando audio.")
        thread {
            val destino = File(cacheDir, "a_$mid.m4a")
            var ok = destino.exists()
            if (!ok) {
                for (i in servidores.indices) {
                    val idx = (servidorActual + i) % servidores.size
                    try {
                        val con = URL(servidores[idx] + "/api/audio?room=$room&id=$mid").openConnection() as HttpURLConnection
                        con.setRequestProperty("Authorization", "Bearer $token")
                        con.connectTimeout = 4000; con.readTimeout = 15000
                        if (con.responseCode == 200) {
                            con.inputStream.use { entrada -> destino.outputStream().use { entrada.copyTo(it) } }
                            ok = true; break
                        }
                    } catch (e: Exception) {}
                }
            }
            handler.post {
                if (!ok) { decir("No se pudo descargar el audio."); return@post }
                try {
                    reproductor?.release()
                    reproductor = MediaPlayer().apply {
                        setDataSource(destino.absolutePath)
                        prepare(); start()
                    }
                    decir("Reproduciendo mensaje de voz.")
                } catch (e: Exception) { decir("No se pudo reproducir el audio.") }
            }
        }
    }

    private fun pantallaAvisos() {
        val l = raiz("Avisos del administrador")
        decir("Cargando avisos.")
        api("GET", "/api/notices") { r ->
            if (r.json?.optBoolean("ok") != true) { decir(errorDe(r)); return@api }
            val arr = r.json.optJSONArray("notices")
            if (arr == null || arr.length() == 0) decir("No hay avisos del administrador.")
            else {
                decir("Hay ${arr.length()} avisos.")
                for (i in 0 until arr.length()) {
                    val n = arr.getJSONObject(i)
                    l.addView(TextView(this).apply {
                        text = n.optString("title") + ". " + n.optString("text")
                        textSize = 18f; setPadding(0, 12, 0, 12)
                    })
                }
            }
        }
        boton(l, "Volver a mis chats") { pantallaChats() }
    }

    private fun pantallaNuevoGrupo() {
        val l = raiz("Nuevo grupo")
        val nombre = campo(l, "Nombre del grupo")
        val desc = campo(l, "Descripción, opcional")
        boton(l, "Crear grupo público, cualquiera puede unirse") { crearGrupo(nombre.text.toString(), desc.text.toString(), "public") }
        boton(l, "Crear grupo privado, solo por invitación") { crearGrupo(nombre.text.toString(), desc.text.toString(), "private") }
        boton(l, "Volver") { pantallaChats() }
    }

    private fun crearGrupo(nombre: String, desc: String, privacidad: String) {
        api("POST", "/api/rooms", mapOf("action" to "create", "name" to nombre, "desc" to desc, "privacy" to privacidad)) { r ->
            if (r.json?.optBoolean("ok") == true) pantallaChat(r.json.optString("id"), r.json.optString("name"), "group")
            else decir(errorDe(r))
        }
    }

    private fun pantallaPersonas(busqueda: String) {
        val l = raiz("Personas")
        decir("Cargando personas.")
        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        l.addView(lista)
        val campoBuscar = campo(l, "Parte del nombre")
        boton(l, "Buscar por nombre") { pantallaPersonas(campoBuscar.text.toString()) }
        boton(l, "Volver a mis chats") { pantallaChats() }
        api("GET", "/api/people?action=search&q=" + Uri.encode(busqueda)) { r ->
            if (r.json?.optBoolean("ok") != true) { decir(errorDe(r)); return@api }
            val arr = r.json.optJSONArray("people")
            if (arr == null || arr.length() == 0) { decir("No se encontró a nadie."); return@api }
            decir("Hay ${arr.length()} personas. Toca una para escribirle en privado.")
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val nombre = p.optString("name")
                val bio = p.optString("bio")
                val etiqueta = if (bio.isEmpty() || bio == "null") nombre else "$nombre. ${bio.take(60)}"
                boton(lista, etiqueta) {
                    api("POST", "/api/rooms", mapOf("action" to "dm", "user" to nombre)) { r2 ->
                        if (r2.json?.optBoolean("ok") == true) pantallaChat(r2.json.optString("id"), nombre, "dm")
                        else decir(errorDe(r2))
                    }
                }
            }
        }
    }

    private fun pantallaGruposPublicos(busqueda: String) {
        val l = raiz("Grupos públicos")
        decir("Cargando grupos.")
        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        l.addView(lista)
        val campoBuscar = campo(l, "Palabra a buscar")
        boton(l, "Buscar grupos") { pantallaGruposPublicos(campoBuscar.text.toString()) }
        boton(l, "Volver a mis chats") { pantallaChats() }
        api("GET", "/api/rooms?action=discover&q=" + Uri.encode(busqueda)) { r ->
            if (r.json?.optBoolean("ok") != true) { decir(errorDe(r)); return@api }
            val arr = r.json.optJSONArray("groups")
            var total = 0
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val g = arr.getJSONObject(i)
                    if (g.optString("privacy") == "private") continue
                    val nombre = g.optString("name")
                    val id = g.optString("id")
                    val miembro = g.optBoolean("member")
                    var etiqueta = "$nombre, ${g.optInt("count")} miembros"
                    if (miembro) etiqueta += ", ya eres miembro"
                    val desc = g.optString("desc")
                    if (desc.isNotEmpty()) etiqueta += ". ${desc.take(60)}"
                    boton(lista, etiqueta) {
                        if (miembro) pantallaChat(id, nombre, "group")
                        else api("POST", "/api/rooms", mapOf("action" to "join", "room" to id)) { r2 ->
                            if (r2.json?.optBoolean("ok") == true) pantallaChat(id, nombre, "group")
                            else decir(errorDe(r2))
                        }
                    }
                    total++
                }
            }
            decir(if (total == 0) "No hay grupos públicos todavía." else "Hay $total grupos públicos. Toca uno para unirte o abrirlo.")
        }
    }

    private fun pantallaCodigo() {
        val l = raiz("Unirme con un código")
        val codigo = campo(l, "Código de invitación, 8 letras y números")
        boton(l, "Unirme al grupo") {
            api("POST", "/api/invite", mapOf("action" to "join", "code" to codigo.text.toString())) { r ->
                if (r.json?.optBoolean("ok") == true) pantallaChat(r.json.optString("id"), r.json.optString("name"), "group")
                else decir(errorDe(r))
            }
        }
        boton(l, "Volver") { pantallaChats() }
    }
}
