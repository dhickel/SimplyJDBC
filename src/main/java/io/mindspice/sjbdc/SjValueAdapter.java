package io.mindspice.sjbdc;

import java.sql.ResultSet;
import java.sql.SQLException;

public interface SjValueAdapter<T> {
    T read(ResultSet resultSet, String column) throws SQLException;
}
