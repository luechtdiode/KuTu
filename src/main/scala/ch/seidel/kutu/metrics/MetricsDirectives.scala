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

import org.apache.pekko.http.scaladsl.model.AttributeKey
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.PathMatcher.{Matched, Unmatched}
import org.apache.pekko.http.scaladsl.server.util.Tuple
import org.apache.pekko.http.scaladsl.server.{Directive, PathMatcher}

/** Holds the response attribute used to label HTTP response metrics by path. */
object PathLabel {
  val key: AttributeKey[String] = AttributeKey[String]("metrics-path-label")
  val Unlabelled: String = "unlabelled"
}

/** Path directives that additionally write a curated, low-cardinality path label
  * onto the response so the metrics handler can expose a stable `path` dimension.
  *
  * Drop-in replacement for `fr.davit.pekko.http.metrics.core.scaladsl.server.HttpMetricsDirectives`.
  */
trait MetricsDirectives {

  def pathLabeled[L](pm: PathMatcher[L]): Directive[L] =
    pathPrefixLabeled(pm ~ PathEnd)

  def pathLabeled[L](pm: PathMatcher[L], label: String): Directive[L] =
    pathPrefixLabeled(pm ~ PathEnd, label)

  def pathPrefixLabeled[L](pm: PathMatcher[L]): Directive[L] =
    rawPathPrefixLabeled(Slash ~ pm)

  def pathPrefixLabeled[L](pm: PathMatcher[L], label: String): Directive[L] =
    rawPathPrefixLabeled(Slash ~ pm, Some(label))

  def rawPathPrefixLabeled[L](pm: PathMatcher[L]): Directive[L] =
    rawPathPrefixLabeled(pm, None)

  def rawPathPrefixLabeled[L](pm: PathMatcher[L], label: String): Directive[L] =
    rawPathPrefixLabeled(pm, Some(label))

  private def rawPathPrefixLabeled[L](pm: PathMatcher[L], label: Option[String]): Directive[L] = {
    implicit val LIsTuple: Tuple[L] = pm.ev
    extractRequestContext.flatMap { ctx =>
      val pathCandidate = ctx.unmatchedPath.toString
      pm(ctx.unmatchedPath) match {
        case Matched(rest, values) =>
          tprovide(values)(using LIsTuple) & mapRequestContext(_ withUnmatchedPath rest) & mapResponse { response =>
            val suffix = response.attribute(PathLabel.key).getOrElse("")
            val pathLabel = label match {
              case Some(l) => "/" + l + suffix
              case None    => pathCandidate.substring(0, pathCandidate.length - rest.charCount) + suffix
            }
            response.addAttribute(PathLabel.key, pathLabel)
          }
        case Unmatched =>
          reject
      }
    }
  }
}

object MetricsDirectives extends MetricsDirectives
