package br.com.yuriserrano.shippingmanager.api;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.config.EnableHypermediaSupport;
import org.springframework.hateoas.mediatype.hal.forms.HalFormsConfiguration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import static org.springframework.hateoas.config.EnableHypermediaSupport.HypermediaType.HAL;
import static org.springframework.hateoas.config.EnableHypermediaSupport.HypermediaType.HAL_FORMS;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;

@Configuration(proxyBeanMethods = false)
@EnableHypermediaSupport(type = {HAL, HAL_FORMS})
class ApiConfiguration extends OncePerRequestFilter {

    static final String ROOT = "/api/v1";

    @Bean
    HalFormsConfiguration forms() {
        return new HalFormsConfiguration().withMapperBuilderCustomizer(builder -> builder
                .addMixIn(ActionModel.class, ActionModel.Forms.class)
                .addMixIn(ShipmentAssembler.Page.class, ActionModel.Forms.class));
    }

    // Only publish origin-relative references, including the servlet context path.
    static Link link(Object invocation, String relation) {
        return Link.of(linkTo(invocation).toUri().getRawPath(), relation);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        chain.doFilter(request, response);
    }
}
