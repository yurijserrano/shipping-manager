package br.com.yuriserrano.shippingmanager.api;

import java.util.Comparator;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Resolve exclusions before MVC selects a handler, especially before performing a mutation. */
@Configuration(proxyBeanMethods = false)
class ApiNegotiation extends HeaderContentNegotiationStrategy implements WebMvcConfigurer {

    private static final List<MediaType> REPRESENTATIONS = List.of(MediaTypes.HAL_JSON, MediaTypes.HAL_FORMS_JSON);

    @Override
    public void configureContentNegotiation(ContentNegotiationConfigurer configurer) {
        configurer.strategies(List.of(this));
    }

    @Override
    public List<MediaType> resolveMediaTypes(NativeWebRequest request) throws HttpMediaTypeNotAcceptableException {
        var accepted = super.resolveMediaTypes(request);
        // Documentation and its static assets use standard MVC media types.
        var servlet = request.getNativeRequest(HttpServletRequest.class);
        if (servlet != null) {
            String path = servlet.getRequestURI().substring(servlet.getContextPath().length());
            if (path.equals("/v3/api-docs") || path.equals("/v3/api-docs.yaml")
                    || path.startsWith("/v3/api-docs/") || path.equals("/swagger-ui.html")
                    || path.startsWith("/swagger-ui/")) {
                return accepted;
            }
        }
        var compatible = REPRESENTATIONS.stream()
                .filter(type -> quality(accepted, type) > 0)
                .sorted(Comparator.<MediaType>comparingDouble(type -> quality(accepted, type)).reversed())
                .toList();
        if (compatible.isEmpty()) {
            throw new HttpMediaTypeNotAcceptableException(REPRESENTATIONS);
        }
        return compatible;
    }

    // A specific q=0 exclusion takes precedence over a less specific positive wildcard.
    static double quality(List<MediaType> accepted, MediaType representation) {
        return accepted.stream().filter(range -> range.includes(representation))
                .max(Comparator.comparingInt(ApiNegotiation::specificity))
                .map(MediaType::getQualityValue).orElse(0.0);
    }

    private static int specificity(MediaType range) {
        if (range.isWildcardType()) {
            return 0;
        }
        return range.getSubtype().equals("*") ? 1 : range.isWildcardSubtype() ? 2 : 3;
    }
}
