package ch.seidel.kutu.http

import ch.seidel.kutu.Config
import ch.seidel.kutu.Config.*
import ch.seidel.kutu.actors.{AthletIndexActor, CompetitionCoordinatorClientActor, ResyncIndex}
import ch.seidel.kutu.domain.DBService
import ch.seidel.kutu.metrics.HttpServerMetrics
import org.apache.pekko.Done
import org.apache.pekko.NotUsed
import org.apache.pekko.actor.{ActorSystem, CoordinatedShutdown}
import org.apache.pekko.http.scaladsl.Http
import org.apache.pekko.http.scaladsl.Http.{IncomingConnection, ServerBinding}
import org.apache.pekko.http.scaladsl.model.HttpRequest
import org.apache.pekko.http.scaladsl.server.Route
import org.apache.pekko.stream.Materializer
import org.apache.pekko.stream.scaladsl.{Flow, Keep, Sink}
import org.slf4j.LoggerFactory

import java.net.{DatagramSocket, InetAddress, NetworkInterface}
import scala.concurrent.duration.*
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.util.Success

object Core extends KuTuSSLContext {
  //  val logger = LoggerFactory.getLogger(this.getClass)
  /**
   * Construct the ActorSystem we will use in our application
   */
  implicit lazy val system: ActorSystem = ActorSystem("KuTuApp") // , Config.config
  implicit lazy val materializer: Materializer = Materializer(system)

  //  val eventRegistryActor: ActorRef = system.actorOf(EventRegistryActor.props, "eventRegistryActor")
  //  val userRegistryActor: ActorRef = system.actorOf(UserRegistryActor.props(eventRegistryActor), "userRegistryActor")
  private var terminated = false
  var serverBinding: Option[Future[Http.ServerBinding]] = None

  def terminate(): Unit = {
    if !terminated then {
      terminated = true
      system.terminate()
    }
  }
}

trait KuTuAppHTTPServer extends ApiService with JsonSupport {
  private val logger = LoggerFactory.getLogger(this.getClass)

  import Core.*
  private implicit val executionContext: ExecutionContext = system.dispatcher

  private val ServerParallelism = 16

  def startServer(): Future[ServerBinding] = {
    serverBinding match {
      case None =>

        DBService.startDB()
        val route: Route = allroutes(id => vereinSecretHashLookup(id), id => extractRegistrationId(id))

        val handler = HttpServerMetrics.meteredRouteHandler(route)
        val baseBuilder = Http().newServerAt(httpInterface, httpPort)
        val serverBuilder = if hasHttpsConfig then baseBuilder.enableHttps(https) else baseBuilder
        val binding: Future[ServerBinding] = serverBuilder
          .connectionSource()
          .toMat(Sink.foreach[IncomingConnection] { connection =>
            HttpServerMetrics.onConnection()
            val handlerFlow = Flow[HttpRequest]
              .mapAsync(ServerParallelism)(handler)
              .watchTermination { (_, done) =>
                done.onComplete(_ => HttpServerMetrics.onDisconnection())
                NotUsed
              }
            connection.handleWith(handlerFlow)
          })(Keep.left)
          .run()
        if hasHttpsConfig then {
          logger.info(s"Server online at https://$httpInterface:$httpPort/")
        } else {
          logger.info(s"Server online at http://$httpInterface:$httpPort/")
        }
        serverBinding = Some(binding)
        binding.foreach { b =>
          CoordinatedShutdown(system).addTask(CoordinatedShutdown.PhaseServiceUnbind, "kutu-http-server") { () =>
            b.unbind().map(_ => Done)
          }
        }
        AthletIndexActor.publish(ResyncIndex)
        binding
      case Some(binding) => binding
    }
  }

  def stopServer(caller: String): Unit = {
    implicit val executionContext: ExecutionContext = system.dispatcher

    serverBinding match {
      case Some(binding) =>
        binding.flatMap(_.unbind()) // trigger unbinding from the port
          .onComplete { done =>
            done.failed.map { ex => log.error(ex, "Failed unbinding") }
          }

        AthletIndexActor.stopAll()
        CompetitionCoordinatorClientActor.stopAll().onComplete(_ => {
          serverBinding = None
          println(caller + " Server stopped")
        })
      case _ =>
    }
  }

  def shutDown(caller: String): Unit = {
    stopServer(caller)
    Core.terminate()
    println(caller + " System terminated")
  }

  def listNetworkAdresses: IterableOnce[String] = {
    import scala.jdk.CollectionConverters.*
    val dgs = new DatagramSocket()

    def mapToInterfaceInfo(n: InetAddress) = {
      val url = if n.getHostAddress.contains(":") then {
        s"${Config.remoteSchema}://[${n.getHostAddress}]:${Config.httpPort}"
      } else {
        s"${Config.remoteSchema}://${n.getHostAddress}:${Config.httpPort}"
      }
      val status = if n.isReachable(2) then {
        val test = try {
          val value = s"$url/"
          Await.result(httpGetClientRequest(value), Duration.Inf).status.intValue()
        } catch {
          case _: Exception => 500
        }
        (url, test)
      } else {
        (url, 500)
      }
      (n, status._1, status._2)
    }

    try {
      dgs.connect(InetAddress.getByAddress(Array[Byte](1, 1, 1, 1)), 53)
      val networkInterface = NetworkInterface
        .getByInetAddress(dgs.getLocalAddress)
      val internetAccessAdresses = if networkInterface == null then List.empty else networkInterface
        .getInetAddresses.asIterator().asScala.map(mapToInterfaceInfo)
        .filter {
          case (_, _, 200) => true
          case _ => false
        }
        .map(_._2)
      //        .toList.mkString("\n"))

      if internetAccessAdresses.iterator.nonEmpty then {
        internetAccessAdresses
      } else {
        NetworkInterface
          .getNetworkInterfaces.asIterator().asScala
          .flatMap {
            _.getInetAddresses.asIterator().asScala.map(mapToInterfaceInfo)
          }
          .filter {
            case (_, _, 200) => true
            case _ => false
          }
          .map(_._2)

      }
    } finally {
      dgs.close()
    }

  }
}
