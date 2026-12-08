/*
 * Copyright 2024 HM Revenue & Customs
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
 */

package uk.gov.hmrc.nisp.views

import com.google.inject.ImplementedBy
import play.api.Logging
import play.api.i18n.{Lang, Messages}
import play.api.mvc.Request
import play.twirl.api.{Html, HtmlFormat}
import uk.gov.hmrc.hmrcfrontend.views.viewmodels.hmrcstandardpage.ServiceURLs
import uk.gov.hmrc.nisp.config.ApplicationConfig
import uk.gov.hmrc.nisp.controllers.auth.AuthenticatedRequest
import uk.gov.hmrc.nisp.controllers.routes
import uk.gov.hmrc.nisp.views.html.components.{additionalScripts, additionalStylesheets}
import uk.gov.hmrc.sca.config.BackLinkConfig
import uk.gov.hmrc.sca.models.{BannerConfig, UrBanner}
import uk.gov.hmrc.sca.services.WrapperService
import uk.gov.hmrc.sca.utils.Keys
import uk.gov.hmrc.sca.views.html.PtaHead

import javax.inject.Inject
import scala.util.{Failure, Success, Try}

@ImplementedBy(classOf[MainImpl])
trait Main {
  def apply(
             pageTitle: String,
             showUrBanner: Boolean = true,
             extendedTitle: Boolean = true,
             optCustomLayout: Option[Html => Html] = None,
             sidebar: Option[Html] = None,
             hideNavBar: Boolean = false,
             researchBanner: Option[UrBanner] = None,
             fullWidth: Boolean = false
           )(
             contentBlock: Html
           )(implicit
             request: Request[?],
             messages: Messages
           ): HtmlFormat.Appendable
}

class MainImpl @Inject()(
                          wrapperService: WrapperService,
                          additionalStyles: additionalStylesheets,
                          additionalScripts: additionalScripts,
                          ptaHead: PtaHead,
                          wrapperConfig: uk.gov.hmrc.sca.config.AppConfig,
                          appConfig: ApplicationConfig
                        ) extends Main with Logging {

  //noinspection ScalaStyle
  override def apply(
                      pageTitle: String,
                      showUrBanner: Boolean,
                      extendedTitle: Boolean,
                      optCustomLayout: Option[Html => Html],
                      sidebar: Option[Html],
                      hideNavBar: Boolean,
                      researchBanner: Option[UrBanner],
                      fullWidth: Boolean
                    )(
                      contentBlock: Html
                    )(implicit request: Request[?], messages: Messages): HtmlFormat.Appendable = {

    val fullPageTitle =
      if (extendedTitle) s"$pageTitle - ${Messages("nisp.title.extension")} - GOV.UK" else pageTitle

    val trustedHelper = Try(request.asInstanceOf[AuthenticatedRequest[?]]) match {
      case Failure(_: java.lang.ClassCastException) => None
      case Success(value) => value.nispAuthedUser.trustedHelper
      case Failure(exception) => throw exception
    }

    val layoutRequest = researchBanner.fold(request) { banner =>
      implicit val lang: Lang = Lang(request.cookies.get("PLAY_LANG").map(_.value).getOrElse("en"))
      val wrapperData = request.attrs.get(Keys.wrapperDataKey).getOrElse(wrapperConfig.fallbackWrapperDataResponse)
      request.addAttr(Keys.wrapperDataKey, wrapperData.copy(
        urBanners = wrapperData.urBanners.filterNot(_.page == banner.page) :+ banner
      ))
    }
    logger.info(s"Request path: ${layoutRequest.path}")
    logger.info(s"Research banner page: ${researchBanner.map(_.page)}")
    logger.info(s"Wrapper data banners: ${layoutRequest.attrs.get(Keys.wrapperDataKey).map(_.urBanners)}")
    logger.info(s"Show UR banner: $showUrBanner")
    wrapperService.standardScaLayout(
      content = contentBlock,
      pageTitle = Some(fullPageTitle),
      serviceNameKey = Some("nisp.title"),
      serviceURLs = ServiceURLs(
        serviceUrl = Some("/check-your-state-pension/account"),
        signOutUrl = Some(routes.StatePensionController.signOut.url),
        accessibilityStatementUrl = Some(appConfig.accessibilityStatementUrl(request.uri))
      ),
      sidebarContent = sidebar,
      backLinkConfig = Some(BackLinkConfig.JsBack),
      scripts = Seq(additionalScripts()),
      styleSheets = Seq(
        additionalStyles(),
        ptaHead()
      ),
      bannerConfig = BannerConfig(
        showAlphaBanner = false,
        showBetaBanner = true,
        showHelpImproveBanner = showUrBanner
      ),
      optTrustedHelper = trustedHelper,
      fullWidth = fullWidth,
      hideMenuBar = hideNavBar
    )(messages, layoutRequest)
  }
}
