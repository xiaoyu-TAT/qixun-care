package com.zzyl.nursing.iot;

import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class AlertChange
{
    private final AlertRecord record;
    private final List<Long> recipients;
    private final boolean resolved;
}
