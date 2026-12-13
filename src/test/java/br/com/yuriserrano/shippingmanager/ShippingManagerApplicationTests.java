package br.com.yuriserrano.shippingmanager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
class ShippingManagerApplicationTests {

    @Test
    void mainStartsTheApplicationContext(@Autowired ConfigurableApplicationContext context) {
        assertThat(context.isActive()).isTrue();
        assertThat(context.getBeansOfType(ShippingManagerApplication.class)).hasSize(1);
    }
}
