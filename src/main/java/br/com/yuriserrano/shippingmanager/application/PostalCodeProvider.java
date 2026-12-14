package br.com.yuriserrano.shippingmanager.application;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;

public interface PostalCodeProvider {

    /**
     * @return the validated location for the requested postal code
     * @throws PostalCodeLookupException if the code does not exist or the provider cannot supply a valid result
     */
    PostalCodeLocation lookup(PostalCode postalCode);
}
