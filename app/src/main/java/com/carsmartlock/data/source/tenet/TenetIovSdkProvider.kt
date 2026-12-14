package com.carsmartlock.data.source.tenet

import android.content.Context
import java.util.ServiceConfigurationError
import java.util.ServiceLoader

/**
 * SPI implemented by an authorized TENET/Chery IOV adapter artifact.
 * The host app deliberately does not bundle a decompiled vendor binary.
 */
interface TenetIovSdkProvider {
    val providerId: String
    fun create(applicationContext: Context): TenetIovSdkPort
}

data class TenetIovSdkDiscovery(
    val port: TenetIovSdkPort?,
    val providerId: String?,
    val diagnostic: String?
) {
    val available: Boolean get() = port != null
}

object TenetIovSdkProviderLoader {
    /**
     * Loads a provider from META-INF/services. Missing or broken optional adapters fail closed:
     * there is no fallback to StarLine and no fabricated IOV readiness.
     */
    fun discover(context: Context): TenetIovSdkDiscovery {
        val applicationContext = context.applicationContext
        return try {
            val providers = ServiceLoader
                .load(TenetIovSdkProvider::class.java, applicationContext.classLoader)
                .iterator()
            if (!providers.hasNext()) {
                TenetIovSdkDiscovery(
                    port = null,
                    providerId = null,
                    diagnostic = "Разрешённый TENET IOV SDK-адаптер не установлен."
                )
            } else {
                val provider = providers.next()
                if (providers.hasNext()) {
                    return TenetIovSdkDiscovery(
                        port = null,
                        providerId = null,
                        diagnostic = "Найдено несколько IOV SDK-адаптеров. Подключение остановлено, чтобы не выбрать источник произвольно."
                    )
                }
                val port = provider.create(applicationContext)
                TenetIovSdkDiscovery(
                    port = port,
                    providerId = provider.providerId.takeIf { it.isNotBlank() },
                    diagnostic = if (port.isInitialized) null else "Адаптер найден, но IOV-сессия ещё не инициализирована."
                )
            }
        } catch (failure: ServiceConfigurationError) {
            TenetIovSdkDiscovery(
                port = null,
                providerId = null,
                diagnostic = "Ошибка загрузки IOV SDK-адаптера: ${failure.javaClass.simpleName}."
            )
        } catch (failure: LinkageError) {
            TenetIovSdkDiscovery(
                port = null,
                providerId = null,
                diagnostic = "Не удалось загрузить нативную зависимость IOV SDK: ${failure.javaClass.simpleName}."
            )
        } catch (failure: Exception) {
            TenetIovSdkDiscovery(
                port = null,
                providerId = null,
                diagnostic = "Не удалось инициализировать IOV SDK-адаптер: ${failure.javaClass.simpleName}."
            )
        }
    }
}
