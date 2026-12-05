package ch.seidel.kutu.http

import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter
import io.prometheus.metrics.model.registry.PrometheusRegistry
import org.apache.pekko.http.scaladsl.model.{ContentType, HttpCharsets, HttpEntity, MediaType, MediaTypes}
import org.apache.pekko.http.scaladsl.server.Directives.{path, *}
import org.apache.pekko.http.scaladsl.server.Route
import org.apache.pekko.util.ByteString

import java.io.ByteArrayOutputStream

trait MetricsController {

  import MetricsController.*

  val metricsroute: Route = (get & path("metrics")) {
    complete(HttpEntity.Strict(TextContentType, ByteString(scrape())))
  }
}

object MetricsController {

  val registry: PrometheusRegistry = PrometheusRegistry.defaultRegistry

  private val writer = PrometheusTextFormatWriter
    .builder()
    .setIncludeCreatedTimestamps(false)
    .build()

  private val TextContentType: ContentType = MediaTypes.`text/plain`
    .withParams(Map("version" -> "0.0.4"))
    .withCharset(HttpCharsets.`UTF-8`)

  private def scrape(): Array[Byte] = {
    val output = new ByteArrayOutputStream()
    writer.write(output, registry.scrape())
    output.toByteArray
  }
}
