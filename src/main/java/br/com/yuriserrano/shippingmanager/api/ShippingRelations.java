package br.com.yuriserrano.shippingmanager.api;

/** Stable extension identifiers, independent of the request host and the local resource targets. */
public final class ShippingRelations {

    public static final String NAMESPACE = "https://github.com/yurijserrano/shipping-manager#rel-";
    public static final String SHIPPING_METHODS = NAMESPACE + "shipping-methods";
    public static final String SHIPMENTS = NAMESPACE + "shipments";
    public static final String REGISTER_QUOTE = NAMESPACE + "register-quote";
    public static final String ROOT = NAMESPACE + "root";
    public static final String CREATE_SHIPMENT = NAMESPACE + "create-shipment";
    public static final String QUOTE = NAMESPACE + "quote";
    public static final String TRACKING = NAMESPACE + "tracking";
    public static final String CHANGE_STATUS = NAMESPACE + "change-status";
    public static final String SHIPMENT = NAMESPACE + "shipment";

    private ShippingRelations() {
    }
}
