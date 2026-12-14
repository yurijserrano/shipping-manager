package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

/** One policy per shipping method, evaluated in catalog order. */
public final class ShippingStrategies {

    private final Map<ShippingMethod, ShippingStrategy> byMethod;

    public ShippingStrategies(List<ShippingStrategy> strategies) {
        var registered = new EnumMap<ShippingMethod, ShippingStrategy>(ShippingMethod.class);
        for (ShippingStrategy strategy : strategies) {
            ShippingMethod method = Objects.requireNonNull(strategy.method(), "strategy method");
            if (registered.putIfAbsent(method, strategy) != null) {
                throw new IllegalArgumentException("Duplicate shipping strategy for " + method);
            }
        }
        var missing = EnumSet.allOf(ShippingMethod.class);
        missing.removeAll(registered.keySet());
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Missing shipping strategies for " + missing);
        }
        byMethod = Collections.unmodifiableMap(registered);
    }

    public List<ShippingOption> calculate(ShippingPackage parcel, ShippingZone zone) {
        Objects.requireNonNull(parcel, "parcel");
        Objects.requireNonNull(zone, "zone");
        var options = new ArrayList<ShippingOption>();
        for (var entry : byMethod.entrySet()) {
            ShippingStrategy strategy = entry.getValue();
            if (strategy.supports(parcel)) {
                ShippingOption option = strategy.calculate(parcel, zone);
                if (option.method() != entry.getKey()) {
                    throw new IllegalStateException("Unexpected option method for " + entry.getKey());
                }
                options.add(option);
            }
        }
        return List.copyOf(options);
    }
}
