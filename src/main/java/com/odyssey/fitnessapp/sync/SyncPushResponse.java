package com.odyssey.fitnessapp.sync;

import java.util.List;

public record SyncPushResponse(List<SyncItemResult> results) {
}
