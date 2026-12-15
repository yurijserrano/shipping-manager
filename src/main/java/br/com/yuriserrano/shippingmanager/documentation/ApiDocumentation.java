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

    @Bean
    OpenAPI shippingApi() {
        return new OpenAPI().servers(List.of(new Server().url("/").description("Local application")))
                .info(new Info().title("Shipping Manager").version("v1").description("""
                        Educational simulation of domestic shipping in Brazil. Run locally on loopback.
                        API v1 uses /api/v1. Application build 0.1.0-SNAPSHOT. No authentication.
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
                        It does not automatically execute HAL-FORMS. In HAL, self identifies the resource,
                        up returns to discovery, collection opens the shipment list and first, prev, next, last
                        navigate pages. Application relation keys are absolute identifiers. Append the names
                        below to `%s`. Compare keys locally. Follow href or target, never fetch the identifier.
                        The same shipments key identifies the embedded list. The names are root (direct API
                        entry, distinct from the hierarchical up link), shipping-methods (catalog),
                        shipments (list), quote (original terms), tracking (history) and shipment (parent).
                        Each HAL-FORMS resource has one _templates.default. A GET targets self with no body.
                        For POST or PATCH, match target to register-quote, create-shipment or change-status
                        and use its method, contentType and properties. Submit fixed values unchanged.
                        Pages have their own GET. Inspect each embedded shipment separately. HAL has no templates.
                        The quote's availability and historical options determine shipment creation. The current
                        shipment state determines transition choices. Expired or used quotes and terminal shipments
                        have no mutation controls. Controls are snapshots, not reservations. The server rechecks
                        persisted state under lock before writing. Inspect current state before retrying a mutation.

                        **HTTP input limits**

                        A body over 64 KiB returns 413. JSON parser limits are depth 4, name length 128,
                        string length 1024 and numeric token length 512. Absolute decimal scale cannot exceed 2048.
                        Unknown or duplicate properties, trailing tokens, invalid scalar coercions, malformed numbers
                        and excessive exponents or scale return 400. Use arbitrary-precision decimal handling.
                        Scientific notation is supported. These transport limits are separate from shipping rules
                        and do not constrain all historical data. No rate limiting is provided.
                        """.formatted(ShippingRelations.NAMESPACE)));
    }
}
