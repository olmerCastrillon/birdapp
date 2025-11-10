package com.example.birdapp

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment


// 1. Data Class para la respuesta JSON
data class BirdData(
    val name: String,
    val imageUrl: String,
    val songUrl: String,
    val dataSheet: String
)

// 2. Interfaz de Retrofit para el servicio API
interface BirdService {
    @GET
    suspend fun getBirdData(@Url url: String): BirdData
}

class BirdDetailActivity : AppCompatActivity(), View.OnClickListener {

    private lateinit var nfcAdapter: NfcAdapter
    private lateinit var pendingIntent: PendingIntent

    private lateinit var birdImageView: ImageView
    private lateinit var nameTextView: TextView
    private lateinit var dataSheetTextView: TextView
    private lateinit var statusTextView: TextView
    private lateinit var retrofitService: BirdService
    private lateinit var playSongButton: Button
    private lateinit var dataSheetButton: Button
    private lateinit var BotonDescarga: Button
    private var currentSongUrl: String = ""

    // URL base por defecto, usada para configurar Retrofit.
    // Aunque usaremos @Url, Retrofit requiere una URL base válida.
    private val BASE_URL = "https://jsonplaceholder.typicode.com/" // Usamos un placeholder
    private var mediaPlayer: MediaPlayer? = null

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bird_detail) // Asegúrate de que el layout coincida

        // Inicialización de vistas
        birdImageView = findViewById(R.id.birdImageView)
        nameTextView = findViewById(R.id.birdNameTextView)
        dataSheetTextView = findViewById(R.id.dataSheetTextView)
        statusTextView = findViewById(R.id.statusTextView)
        playSongButton = findViewById(R.id.dataSheetButton)
        dataSheetButton = findViewById(R.id.dataSheetButton)
        BotonDescarga = findViewById(R.id.buttonDescargaSonido)
        //dataSheetTextView.visibility= View.VISIBLE
        playSongButton.visibility = View.VISIBLE

        //dataSheetTextView.visibility= View.VISIBLE
        // 3. Inicialización de Retrofit
        val gson = GsonBuilder().create()
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
        retrofitService = retrofit.create(BirdService::class.java)


        // 4. Inicialización de NFC
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            statusTextView.text = "Error: Este dispositivo no soporta NFC."
            return
        }

        // Crear un PendingIntent para que Android sepa a qué actividad redirigir el NFC Intent
        // FLAG_IMMUTABLE es requerido en versiones recientes de Android
        pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        // Intentar manejar la NFC si la actividad se lanzó por un tag
        if (intent != null) {
            handleNfcIntent(intent)
        } else {
            statusTextView.text = "Esperando un tag NFC..."
        }
    }

    private fun getPendingIntent(): PendingIntent {
        val intent = Intent(this, javaClass).apply {
            // Bandera para asegurar que el intent anterior se reemplace
            addFlags(Intent.FLAG_RECEIVER_REPLACE_PENDING)

        }
        dataSheetTextView.visibility = View.INVISIBLE
        // FLAG_MUTABLE permite al sistema NFC rellenar los datos del tag.
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_MUTABLE
        )
    }

    private fun playBirdSong(songUrl: String) {
        releaseMediaPlayer() // Detiene la reproducción previa antes de comenzar una nueva

        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            try {
                // Establece la fuente de audio desde la URL
                setDataSource(songUrl)
                prepareAsync() // Prepara asíncronamente (sin bloquear la UI)

                // Inicia la reproducción una vez que la preparación esté completa
                setOnPreparedListener {
                    it.start()
                    Toast.makeText(
                        this@BirdDetailActivity,
                        "Reproduciendo canto...",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                // Manejo de errores durante la reproducción
                setOnErrorListener { _, what, extra ->
                    Log.e("MEDIA_PLAYER", "Error al reproducir audio: $what, $extra")
                    Toast.makeText(
                        this@BirdDetailActivity,
                        "Error al reproducir el canto del ave.",
                        Toast.LENGTH_LONG
                    ).show()
                    releaseMediaPlayer()
                    false
                }
            } catch (e: Exception) {
                Log.e("MEDIA_PLAYER", "Error al configurar la fuente de datos: ${e.message}")
                Toast.makeText(
                    this@BirdDetailActivity,
                    "URL de audio no válida o inaccesible.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun releaseMediaPlayer() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
    }
    fun descargarAudio(context: Context, urlDescarga: String, nombreArchivo: String) {

        // 1. Obtener el servicio DownloadManager
        val downloadManager = context.getSystemService(DOWNLOAD_SERVICE) as DownloadManager

        // 2. Crear la solicitud de descarga
        val uri = Uri.parse(urlDescarga)
        val request = DownloadManager.Request(uri)

            // 3. Configurar la solicitud
            .setTitle(nombreArchivo) // Título que se muestra en la notificación
            .setDescription("Descargando audio...") // Descripción

            // Permite la descarga solo en Wi-Fi si es necesario, si no, usa NETWORK_MOBILE
            .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE)

            // Mostrar la descarga en la barra de notificaciones
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

            // Establecer dónde guardar el archivo
            // Environment.DIRECTORY_DOWNLOADS es la carpeta de Descargas del sistema
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nombreArchivo)

        // 4. Poner en cola la descarga
        downloadManager.enqueue(request)
    }

    override fun onResume() {
        super.onResume()

        NfcAdapter.getDefaultAdapter(this)?.let { adapter ->
            // 2. Crea el intent que se usará para devolver el tag a esta Activity
            pendingIntent = getPendingIntent()

            // 3. ACTIVA EL FOREGROUND DISPATCH: Empieza a escuchar los tags.
            // Si se detecta un tag, se enviará a onNewIntent()
            adapter.enableForegroundDispatch(this, pendingIntent, null, null)
        }
        // Verificar y mostrar el diálogo si NFC está desactivado
        if (nfcAdapter.isEnabled) {
            // Habilita la detección de NFC en primer plano
            nfcAdapter.enableForegroundDispatch(this, pendingIntent, null, null)
        } else {
            showNfcSettingsDialog()
        }
    }

    override fun onPause() {
        super.onPause()

        NfcAdapter.getDefaultAdapter(this)?.disableForegroundDispatch(this)
        releaseMediaPlayer() // Detiene la reproducción al salir de la Activity
        // Deshabilita la detección en primer plano cuando la app está en segundo plano
        nfcAdapter.disableForegroundDispatch(this)
    }

    // 5. Manejo del Intent cuando un tag es detectado
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    // 6. Lógica de manejo de NFC
    private fun handleNfcIntent(intent: Intent) {
        // Solo procesamos si el intent es de NFC y contiene datos NDEF
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action) {
            statusTextView.text = "Tag NFC detectado. Leyendo..."

            // Recuperar los mensajes NDEF
            val rawMessages = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            if (rawMessages != null && rawMessages.isNotEmpty()) {
                val ndefMessage = rawMessages[0] as NdefMessage
                val records = ndefMessage.records

                // Buscar el registro de URL/URI
                for (record in records) {
                    if (record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(
                            NdefRecord.RTD_URI
                        )
                    ) {
                        // El payload del URI Record incluye un prefijo de URI.
                        // El método createUriRecord() de NdefRecord puede facilitar la extracción del URI,
                        // pero aquí usamos la extracción manual simple para garantizar compatibilidad.
                        val uriString = record.toUri().toString()//.substring(0)

                        // Asegurarse de que la URL sea válida para la API
                        if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                            statusTextView.text = "URL encontrada: $uriString. Llamando a la API..."
                            fetchBirdData(uriString)
                            return
                        }
                    }
                }
                statusTextView.text =
                    "Error: Tag NFC no contiene una URL válida (NDEF URI).\n" + records[0].toUri()
                        .toString()
            }
        }
    }

    // 7. Llamada a la API de forma asíncrona
    private fun fetchBirdData(url: String) {
        statusTextView.text = url

        lifecycleScope.launch {
            try {
                // Ejecución en un hilo de IO (red)
                val birdData = withContext(Dispatchers.IO) {
                    // Nota: Si la URL del tag ya es la URL de API completa, se usa directamente.
                    retrofitService.getBirdData(url)
                }

                // Si la respuesta es exitosa, actualiza la UI en el hilo principal
                updateUI(birdData)
                statusTextView.text = "Datos de ${birdData.name} cargados exitosamente."

            } catch (e: Exception) {
                // Manejo de errores de red o conversión (hilo principal)
                e.printStackTrace()
                statusTextView.text = "Error al cargar datos del ave: ${e.message}"
                clearUI()
            }
        }
    }

    // 8. Actualización de la Interfaz de Usuario
    private fun updateUI(data: BirdData) {
        nameTextView.text = data.name
        dataSheetTextView.text = data.dataSheet

        // Usar Glide para cargar la imagen de forma eficiente
        // Nota: Si no tienes los drawables personalizados, usa los genéricos de Android.
        Glide.with(this)
            .load(data.imageUrl)
            .placeholder(R.drawable.ic_placeholder_bird) // <-- Usar tu nuevo archivo
            .error(R.drawable.ic_error_bird)           // <-- Usar tu nuevo archivo
            .into(birdImageView)
        currentSongUrl = data.songUrl


        playBirdSong(data.songUrl)

    }

    // 9. Mostrar un diálogo si NFC está desactivado
    private fun showNfcSettingsDialog() {
        AlertDialog.Builder(this)
            .setTitle("NFC Desactivado")
            .setMessage("Para usar esta aplicación, por favor activa NFC en la configuración de tu teléfono.")
            .setPositiveButton("Ir a Configuración") { dialog, which ->
                startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
            }
            .setNegativeButton("Cancelar") { dialog, which ->
                statusTextView.text =
                    "NFC está desactivado. Pulsa Ejecutar de nuevo después de activarlo."
            }
            .show()
    }

    // 10. Limpiar la UI
    @SuppressLint("SetTextI18n")
    private fun clearUI() {
        nameTextView.text = "Nombre del Ave"
        dataSheetTextView.text = "Ficha técnica no disponible."
        birdImageView.setImageResource(android.R.drawable.ic_menu_gallery)
    }

    override fun onClick(p0: View) {
        var NombreArchivo: List<String>
        NombreArchivo = currentSongUrl.split("/")
        var NombreFinal: String
        NombreFinal = NombreArchivo[(NombreArchivo.size) - 1].removeSuffix(".json")

        when (p0.id) {
            R.id.dataSheetButton -> dataSheetTextView.visibility = View.VISIBLE
            R.id.playSongButton -> if (currentSongUrl.isNotEmpty()) {
                // Si ya hay una reproducción en curso, se detiene y se inicia una nueva.
                releaseMediaPlayer()
                playBirdSong(currentSongUrl) // Llama a la función de reproducción
            } else {
                Toast.makeText(this, "No hay URL de canto disponible.", Toast.LENGTH_SHORT).show()
                dataSheetTextView.text = "Cancion no disponible"
            }
            R.id.buttonDescargaSonido -> descargarAudio(
                this,
                "http://190.67.175.223:8000/audio-reproducible/" + NombreFinal,
                NombreFinal
            )
        }
    }


}
