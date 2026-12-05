package ch.seidel.kutu.metrics

import ch.seidel.kutu.http.MetricsController
import ch.seidel.kutu.metrics.MetricsDirectives.*
import org.apache.pekko.http.scaladsl.model.{HttpMethods, HttpRequest, StatusCodes}
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.testkit.ScalatestRouteTest
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import scala.concurrent.Await
import scala.concurrent.duration.*

class HttpMetricsSpec extends AnyWordSpec with Matchers with ScalatestRouteTest {

  private val testPath = "metrics-spec-path"

  "HttpServerMetrics" should {
    "record a labeled response and expose it through /metrics" in {
      val route = pathLabeled(testPath, testPath) { complete("ok") }
      val handler = HttpServerMetrics.meteredRouteHandler(route)

      val response = Await.result(handler(HttpRequest(HttpMethods.GET, s"/$testPath")), 10.seconds)
      response.status should ===(StatusCodes.OK)

      Get("/metrics") ~> new MetricsController {}.metricsroute ~> check {
        contentType.mediaType.mainType should ===("text")
        contentType.mediaType.subType should ===("plain")
        val body = responseAs[String]
        body should include("kutuapp_responses_total")
        body should include("kutuapp_requests_total")
        body should include(s"""path="/$testPath"""")
        body should include("status=\"2xx\"")
      }
    }
  }
}
