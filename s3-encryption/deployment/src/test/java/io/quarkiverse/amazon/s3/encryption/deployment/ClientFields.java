package io.quarkiverse.amazon.s3.encryption.deployment;

final class ClientFields {
    private ClientFields() {
    }

    static Object field(Object object, String name) throws Exception {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
}
