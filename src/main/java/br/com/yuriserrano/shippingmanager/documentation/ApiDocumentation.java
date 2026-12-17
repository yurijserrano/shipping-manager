package br.com.yuriserrano.shippingmanager.documentation;

import java.util.List;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.yuriserrano.shippingmanager.api.ShippingRelations;

@Configuration(proxyBeanMethods = false)
class ApiDocumentation {

    private static final String APPLICATION_VERSION = "1.0.0";

    @Bean
    OpenAPI shippingApi() {
        return new OpenAPI().servers(List.of(new Server().url("/").description("Local application")))
                .info(new Info().title("Shipping Manager").version(APPLICATION_VERSION).description("""
                        Educational simulation of domestic shipping in Brazil. Run locally on loopback.
                        API v1 uses /api/v1. Application build %s. No authentication.
                        Example IDs are illustrative. Use the Location or self link from your own 201 response.

                        **Media and errors**

                        HAL is the default for absent Accept or */*. Positive quality values rank supported
                        representations and a specific q=0 excludes that type. Accepting only application/json
                        returns 406. Send mutations as application/json (otherwise 415). To request forms and
                        RFC 9457 problems use `Accept: application/prs.hal-forms+json, application/problem+json`.
                        If a problem is unacceptable, the error status can have an empty body. Content-Type
                        identifies the selected representation. Responses vary on Accept and use no-store.
                        Application errors handled by Spring MVC use RFC 9457 Problem Details when accepted.
                        Servlet container or infrastructure errors can occur before MVC or outside its handler.
                        These transport rejections may use a different representation or no body. Always check
                        the HTTP status and protocol headers independently of the response body.
                        Timestamps are UTC with up to nine fractional digits. Prices are historical BRL amounts.

                        **Using the controls**

                        OpenAPI describes capabilities. Swagger UI sends requests for the operation you select.
                        It does not automatically execute HAL-FORMS. HAL and HAL-FORMS share the same links.
                        Registered keys stay unprefixed. `self` identifies the resource, `up` leads from the catalog
                        to its parent (the API entry point) and `collection` opens the shipment list.
                        Use `first`, `prev`, `next` and `last` to navigate pages when present.

                        Both groups below use absolute URI keys. Append each extension name to
                        `%s` to get the full key. Follow the link's href, never the identifier.

                        **Navigation**

                        - GET `shipping-methods` opens the method catalog from the API entry point.
                        - GET `shipments` opens the shipment list from the entry point.
                          Its full key also names the embedded list.
                        - GET `root` leads directly from a quote to the API entry point.
                        - GET `quote` retrieves the original quote for a shipment.
                        - GET `tracking` retrieves the shipment's event history.
                        - GET `shipment` returns from the history to its shipment.

                        **Actions**

                        - POST `register-quote` creates a quote for one package from the API entry point.
                        - POST `create-shipment` creates a shipment using an offered method. Only available quotes
                          (unused and within their validity period) expose this link.
                        - PATCH `change-status` changes a shipment's status. Only shipments with allowed transitions
                          expose this link. Delivered and cancelled shipments have none.

                        HAL has no templates. Each HAL-FORMS resource has one `_templates.default`.
                        A GET targets self with no body. Pages have their own GET. Inspect each embedded shipment
                        separately. For a mutation, match target to the action link's href and use the template's
                        method, contentType and properties. Submit fixed values unchanged. Controls are snapshots.
                        The server rechecks quote availability and shipment transitions under lock.
                        Inspect current state before retrying a mutation.

                        **HTTP input limits**

                        A body over 64 KiB returns 413. JSON parser limits are depth 4, name length 128,
                        string length 1024 and numeric token length 512. Absolute decimal scale cannot exceed 2048.
                        Unknown or duplicate properties, trailing tokens, invalid scalar coercions, malformed numbers
                        and excessive exponents or scale return 400. Use arbitrary-precision decimal handling.
                        Scientific notation is supported. These transport limits are separate from shipping rules
                        and do not constrain all historical data. No rate limiting is provided.
                        """.formatted(APPLICATION_VERSION, ShippingRelations.NAMESPACE)));
    }
}
