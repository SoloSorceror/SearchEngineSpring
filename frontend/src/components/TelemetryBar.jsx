function getStatusBadgeClass(status) {
  if (status === 'UP') return 'badge badge-up';
  if (status === 'STARTING') return 'badge badge-starting';
  return 'badge badge-offline';
}

function getCacheBadgeClass(cacheStatus) {
  if (cacheStatus === 'L1_HIT') return 'badge badge-l1';
  if (cacheStatus === 'L2_HIT') return 'badge badge-l2';
  if (cacheStatus === 'MISS') return 'badge badge-miss';
  return 'badge badge-none';
}

export default function TelemetryBar({ health, lastMeta }) {
  const nodeStatus = health?.status || 'OFFLINE';
  const indexedDocs = health?.indexedDocumentCount ?? 0;
  const totalDocs = health?.documentCount ?? 0;
  const servedBy = lastMeta?.servedBy || health?.servedBy || '—';
  const cacheStatus = lastMeta?.cacheStatus || 'NONE';
  const latency = lastMeta?.latencyMs !== undefined ? `${lastMeta.latencyMs.toFixed(2)} ms` : '—';
  const indexVersion = lastMeta?.indexVersion ?? health?.indexVersion ?? 0;

  return (
    <div className="telemetry-bar" aria-label="Live node telemetry">
      <div className="telemetry-inner">
        <div className="telemetry-item">
          <span className="telemetry-label">Node:</span>
          <span className={getStatusBadgeClass(nodeStatus)}>{nodeStatus}</span>
        </div>

        <div className="telemetry-item">
          <span className="telemetry-label">Served By:</span>
          <span className="telemetry-value">{servedBy}</span>
        </div>

        <div className="telemetry-item">
          <span className="telemetry-label">Cache:</span>
          <span className={getCacheBadgeClass(cacheStatus)}>{cacheStatus}</span>
        </div>

        <div className="telemetry-item">
          <span className="telemetry-label">Latency:</span>
          <span className="telemetry-value">{latency}</span>
        </div>

        <div className="telemetry-item">
          <span className="telemetry-label">Docs Indexed:</span>
          <span className="telemetry-value">
            {indexedDocs} / {totalDocs}
          </span>
        </div>

        <div className="telemetry-item">
          <span className="telemetry-label">Index Version:</span>
          <span className="telemetry-value">v{indexVersion}</span>
        </div>
      </div>
    </div>
  );
}
