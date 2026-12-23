package com.yision.fluidlogistics.content.logistics.factoryGauge;

final class RestockNetworkScanPolicy {
	private RestockNetworkScanPolicy() {
	}

	static boolean shouldScan(long shortage, int effectiveThreshold, int maxRequestPerBatch,
		long remainingPromiseCapacity) {
		return shortage >= effectiveThreshold && maxRequestPerBatch > 0 && remainingPromiseCapacity > 0;
	}
}
