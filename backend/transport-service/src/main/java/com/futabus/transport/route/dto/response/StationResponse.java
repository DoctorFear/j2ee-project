package com.futabus.transport.route.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.futabus.transport.route.enums.StationStatus;
import com.futabus.transport.route.enums.StationType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class StationResponse {
    Long id;

    String name;

    String address;

    StationType type;

    StationStatus status;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    List<StationAddressResponse> addresses;
}
