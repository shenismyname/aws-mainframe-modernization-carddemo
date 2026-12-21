package com.carddemo.copybook;

public interface CopybookCodec<T> {

    int recordLength();

    int dataLength();

    T parse(String record);

    String format(T entity);

    default T parseEbcdic(byte[] rawRecord) {
        return parse(new String(rawRecord, FixedWidthLine.EBCDIC_CP037));
    }

    default byte[] formatEbcdic(T entity) {
        return format(entity).getBytes(FixedWidthLine.EBCDIC_CP037);
    }
}
