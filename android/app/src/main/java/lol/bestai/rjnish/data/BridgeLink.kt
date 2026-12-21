package lol.bestai.rjnish.data

import android.content.Context
import android.util.Base64
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object BridgeLink {
    const val PORT = 18787
    data class Peer(val host: String, val cert: X509Certificate) {
        val origin get() = "https://$host:$PORT"
        val fingerprint get() = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .take(10).joinToString("") { "%02X".format(it) }.chunked(4).joinToString(" ")
    }
    @Volatile private var peer: Peer? = null
    val ready get() = peer != null

    fun restore(context: Context) {
        val prefs = context.getSharedPreferences("rjnish_prefs", Context.MODE_PRIVATE)
        peer = runCatching {
            val host = requireNotNull(prefs.getString("peer",null))
            val bytes = Base64.decode(requireNotNull(prefs.getString("cert",null)),Base64.NO_WRAP)
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate
            Peer(host,cert).also {
                val config = PrefsStore(context).load()
                require(config.lanUrl == it.origin && config.authToken.isNotBlank())
            }
        }.getOrNull()
    }

    // Capture the public certificate and abort. No HTTP data is sent on this socket.
    fun inspect(host:String):Peer {
        val octets=host.split('.')
        require(octets.size==4 && octets.all { (it.toIntOrNull() ?: -1) in 0..255 && it.toInt().toString()==it })
        var candidate:X509Certificate?=null
        val probe=object:X509TrustManager {
            override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain:Array<X509Certificate>,type:String) { throw CertificateException() }
            override fun checkServerTrusted(chain:Array<X509Certificate>,type:String) {
                candidate=chain.firstOrNull()
                throw CertificateException("Verify the computer first")
            }
        }
        val tls=SSLContext.getInstance("TLS").apply { init(null,arrayOf(probe),null) }
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host,PORT),5000)
            socket.soTimeout=5000
            try {
                (tls.socketFactory.createSocket(socket,host,PORT,true) as SSLSocket).use { it.startHandshake() }
            } catch(e:IOException) { if(candidate==null) throw e }
        }
        val cert=requireNotNull(candidate)
        cert.checkValidity()
        return Peer(host,cert)
    }

    private fun trusted(p:Peer):OkHttpClient.Builder {
        val store=KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null,null)
            setCertificateEntry("computer",p.cert)
        }
        val factory=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(store)
        val trust=factory.trustManagers.filterIsInstance<X509TrustManager>().single()
        val tls=SSLContext.getInstance("TLS").apply { init(null,arrayOf(trust),null) }
        return OkHttpClient.Builder().sslSocketFactory(tls.socketFactory,trust)
            .certificatePinner(CertificatePinner.Builder().add(p.host,CertificatePinner.pin(p.cert)).build())
            .followRedirects(false).followSslRedirects(false)
            .addInterceptor { chain ->
                val url=chain.request().url
                if(!url.isHttps || url.host!=p.host || url.port!=PORT) throw IOException("Unpaired destination")
                chain.proceed(chain.request())
            }
    }

    fun builder():OkHttpClient.Builder = peer?.let(::trusted) ?: OkHttpClient.Builder().addInterceptor {
        throw IOException("Pair a computer first")
    }

    fun pair(context:Context,p:Peer,code:String) {
        require(code.matches(Regex("[0-9]{8}")))
        val body=JSONObject().put("code",code).toString().toRequestBody("application/json".toMediaType())
        val req=Request.Builder().url(p.origin+"/pair").post(body).build()
        val token=trusted(p).callTimeout(10,TimeUnit.SECONDS).build().newCall(req).execute().use {
            if(!it.isSuccessful) throw IOException("Pairing declined")
            JSONObject(it.body!!.string()).getString("token").also { t -> require(t.length>=32) }
        }
        check(context.getSharedPreferences("rjnish_prefs",Context.MODE_PRIVATE).edit()
            .putString("cert",Base64.encodeToString(p.cert.encoded,Base64.NO_WRAP))
            .putString("peer",p.host).putString("lan_url",p.origin)
            .putString("auth_token",token).commit())
        peer=p
        RjnishClient.reset()
    }
}
