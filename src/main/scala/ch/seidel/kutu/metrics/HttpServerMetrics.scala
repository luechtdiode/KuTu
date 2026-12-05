/*
 * Copyright 2019 Michel Davit
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Adapted from fr.davit pekko-http-metrics (Apache-2.0) for KuTu.
 */
package ch.seidel.kutu.metrics

import ch.seidel.kutu.Config
import io.prometheus.metrics.core.metrics.{Counter, Gauge, Histogram, Summary}
import io.prometheus.metrics.model.registry.PrometheusRegistry
import io.prometheus.metrics.model.snapshots.PrometheusNaming
import org.apache.pekko.actor.ClassicActorSystemProvider
import org.apache.pekko.http.scaladsl.model.*
import org.apache.pekko.http.scaladsl.server.{ExceptionHandler, RejectionHandler, Route}
import org.apache.pekko.http.scaladsl.settings.RoutingSettings
import org.apache.pekko.stream.scaladsl.{Flow, Sink}
import org.apache.pekko.util.ByteString

import scala.concurrent.duration.*
import scala.concurrent.{ExecutionContext, Future}

/** Native replacement for `fr.davit` HTTP server metrics.
  *
  * Exposes the same Prometheus series, label dimensions and bucket/quantile
  * configuration as `fr.davit:pekko-http-metrics-prometheus` 2.1.0, but without
  * depending on a build that is incompatible with Pekko HTTP 2.
  */
object HttpServerMetrics {

  private val MethodLabelName = "method"
  private val StatusLabelName = "status"
  private val PathLabelName   = "path"

  private val DurationBuckets: Array[Double] =
    Array(0.005, 0.01, 0.025, 0.05, 0.075, 0.1, 0.25, 0.5, 0.75, 1.0, 2.5, 5.0, 7.5, 10.0)

  private val Namespace: String = PrometheusNaming.sanitizeMetricName(Config.metricsNamespaceName)

  private def metricName(name: String): String = s"${Namespace}_${name}"

  private val registry: PrometheusRegistry = PrometheusRegistry.defaultRegistry

  private val TraceTimestampKey: AttributeKey[Deadline] = AttributeKey[Deadline]("trace-time")

  private val requests: Counter = Counter.builder()
    .name(metricName("requests_total"))
    .help("Total HTTP requests")
    .labelNames(MethodLabelName)
    .register(registry)

  private val requestsActive: Gauge = Gauge.builder()
    .name(metricName("requests_active"))
    .help("Active HTTP requests")
    .labelNames(MethodLabelName)
    .register(registry)

  private val requestsFailures: Counter = Counter.builder()
    .name(metricName("requests_failures_total"))
    .help("Total unserved requests")
    .labelNames(MethodLabelName)
    .register(registry)

  private val requestsSize: Summary = Summary.builder()
    .name(metricName("requests_size_bytes"))
    .help("HTTP request size")
    .labelNames(MethodLabelName)
    .quantile(0.75, 0.025)
    .quantile(0.95, 0.005)
    .quantile(0.98, 0.002)
    .quantile(0.99, 0.001)
    .quantile(0.999, 0.0001)
    .maxAgeSeconds(600)
    .numberOfAgeBuckets(5)
    .register(registry)

  private val responses: Counter = Counter.builder()
    .name(metricName("responses_total"))
    .help("HTTP responses")
    .labelNames(MethodLabelName, StatusLabelName, PathLabelName)
    .register(registry)

  private val responsesErrors: Counter = Counter.builder()
    .name(metricName("responses_errors_total"))
    .help("Total HTTP errors")
    .labelNames(MethodLabelName, StatusLabelName, PathLabelName)
    .register(registry)

  private val responsesDuration: Histogram = Histogram.builder()
    .name(metricName("responses_duration_seconds"))
    .help("HTTP response duration")
    .labelNames(MethodLabelName, StatusLabelName, PathLabelName)
    .classicOnly()
    .classicUpperBounds(DurationBuckets*)
    .register(registry)

  private val responsesSize: Summary = Summary.builder()
    .name(metricName("responses_size_bytes"))
    .help("HTTP response size")
    .labelNames(MethodLabelName, StatusLabelName, PathLabelName)
    .quantile(0.75, 0.025)
    .quantile(0.95, 0.005)
    .quantile(0.98, 0.002)
    .quantile(0.99, 0.001)
    .quantile(0.999, 0.0001)
    .maxAgeSeconds(600)
    .numberOfAgeBuckets(5)
    .register(registry)

  private val connections: Counter = Counter.builder()
    .name(metricName("connections_total"))
    .help("Total TCP connections")
    .register(registry)

  private val connectionsActive: Gauge = Gauge.builder()
    .name(metricName("connections_active"))
    .help("Active TCP connections")
    .register(registry)

  def onConnection(): Unit = {
    connections.inc()
    connectionsActive.inc()
  }

  def onDisconnection(): Unit = connectionsActive.dec()

  def onRequest(request: HttpRequest): HttpRequest = {
    val start = Deadline.now
    val method = request.method.value
    requestsActive.labelValues(method).inc()
    requests.labelValues(method).inc()

    val entity: RequestEntity = request.entity match {
      case data: HttpEntity.Strict =>
        requestsSize.labelValues(method).observe(data.contentLength.toDouble)
        data
      case data: HttpEntity.Default =>
        requestsSize.labelValues(method).observe(data.contentLength.toDouble)
        data
      case data: HttpEntity.Chunked =>
        val collectSizeSink = Flow[ByteString]
          .map(_.length)
          .fold(0L)(_ + _)
          .to(Sink.foreach(size => requestsSize.labelValues(method).observe(size.toDouble)))
        data.transformDataBytes(Flow[ByteString].alsoTo(collectSizeSink))
    }

    request.addAttribute(TraceTimestampKey, start).withEntity(entity)
  }

  def onResponse(request: HttpRequest, response: HttpResponse): HttpResponse = {
    val start = request.attribute(TraceTimestampKey).getOrElse(Deadline.now)
    val method = request.method.value
    val reqLabels = Array(method)
    val respLabels = Array(
      method,
      statusGroup(response.status),
      response.attribute(PathLabel.key).getOrElse(PathLabel.Unlabelled)
    )

    requestsActive.labelValues(reqLabels*).dec()
    responses.labelValues(respLabels*).inc()
    if (response.status.isFailure) {
      responsesErrors.labelValues(respLabels*).inc()
    }

    response.entity match {
      case data: HttpEntity.Strict =>
        responsesSize.labelValues(respLabels*).observe(data.contentLength.toDouble)
        responsesDuration.labelValues(respLabels*).observe(elapsedSeconds(start))
        response
      case data: HttpEntity.Default =>
        responsesSize.labelValues(respLabels*).observe(data.contentLength.toDouble)
        responsesDuration.labelValues(respLabels*).observe(elapsedSeconds(start))
        response
      case _: HttpEntity.Chunked | _: HttpEntity.CloseDelimited =>
        val collectSizeSink = Flow[ByteString]
          .map(_.length)
          .fold(0L)(_ + _)
          .to(Sink.foreach { size =>
            responsesSize.labelValues(respLabels*).observe(size.toDouble)
            responsesDuration.labelValues(respLabels*).observe(elapsedSeconds(start))
          })
        response.transformEntityDataBytes(Flow[ByteString].alsoTo(collectSizeSink))
    }
  }

  def onFailure(request: HttpRequest, cause: Throwable): Throwable = {
    val method = request.method.value
    requestsActive.labelValues(method).dec()
    requestsFailures.labelValues(method).inc()
    cause
  }

  /** Turns a route into a metered HTTP handler.
    *
    * The handler is function based (one Future per request) and therefore safe
    * for HTTP/2 multiplexing, unlike a request/response pairing stream stage.
    */
  def meteredRouteHandler(route: Route)(using system: ClassicActorSystemProvider): HttpRequest => Future[HttpResponse] = {
    import org.apache.pekko.http.scaladsl.server.Directives.*

    given ExecutionContext = system.classicSystem.dispatcher

    val routingSettings = RoutingSettings(system)
    val defaultExceptionHandler = ExceptionHandler.default(routingSettings)
    val exceptionHandler: ExceptionHandler = ExceptionHandler {
      case cause if defaultExceptionHandler.isDefinedAt(cause) =>
        mapResponse(markUnhandled)(defaultExceptionHandler(cause))
    }
    val rejectionHandler = RejectionHandler.default.mapRejectionResponse(markUnhandled)

    val sealedRoute: Route =
      handleExceptions(exceptionHandler) {
        handleRejections(rejectionHandler) {
          route
        }
      }

    val handler = Route.toFunction(sealedRoute)

    request => {
      val meteredRequest = onRequest(request)
      handler(meteredRequest).transform(
        response => onResponse(meteredRequest, response),
        cause => onFailure(meteredRequest, cause)
      )
    }
  }

  private def elapsedSeconds(start: Deadline): Double =
    (Deadline.now - start).toMillis.toDouble / 1000.0

  private def statusGroup(status: StatusCode): String = status match {
    case _: StatusCodes.Success     => "2xx"
    case _: StatusCodes.Redirection => "3xx"
    case _: StatusCodes.ClientError => "4xx"
    case _: StatusCodes.ServerError => "5xx"
    case _                          => "other"
  }

  private def markUnhandled(response: HttpResponse): HttpResponse =
    response.addAttribute(PathLabel.key, "unhandled")
}
