import React, { useState } from 'react';
import axios from 'axios';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts';

const API_BASE = 'http://localhost:8080/api';

export default function App() {
  const [host, setHost] = useState('localhost');
  const [port, setPort] = useState('3306');
  const [dbName, setDbName] = useState('ecommerce_ai');
  const [username, setUsername] = useState('root');
  const [password, setPassword] = useState('');
  const [schema, setSchema] = useState<Record<string, string[]> | null>(null);

  const [question, setQuestion] = useState('Show total order amount per city for delivered orders');
  const [generatedSql, setGeneratedSql] = useState('');
  const [rows, setRows] = useState<Record<string, any>[]>([]);
  const [optimization, setOptimization] = useState<any>(null);
  const [schemaIssues, setSchemaIssues] = useState<any[] | null>(null);
  const [activeTab, setActiveTab] = useState<'table' | 'chart' | 'optimize'>('table');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const handleConnect = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    try {
      const res = await axios.post(`${API_BASE}/connect`, { host, port, dbName, username, password });
      setSchema(res.data.schema);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to connect to MySQL.');
    } finally {
      setLoading(false);
    }
  };

  const handleAskAi = async (useEditedSql = false) => {
    setLoading(true);
    setError('');
    try {
      const payload = useEditedSql ? { sql: generatedSql } : { question };
      const res = await axios.post(`${API_BASE}/query`, payload);
      setGeneratedSql(res.data.generatedSql);
      setRows(res.data.rows || []);
      setOptimization(res.data.optimization);
      setActiveTab('table');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Query execution failed.');
    } finally {
      setLoading(false);
    }
  };
  const handleAuditSchema = async () => {
  setLoading(true);
  setError('');
  try {
    const res = await axios.get(`${API_BASE}/schema/audit`);
    setSchemaIssues(res.data.issues || []);
  } catch (err: any) {
    setError(err.response?.data?.error || 'Schema audit failed.');
  } finally {
    setLoading(false);
  }
};


  const firstRow = rows.length > 0 ? rows[0] : {};
  const columns = Object.keys(firstRow);
  const numericCol = columns.find((col) => typeof firstRow[col] === 'number');
  const labelCol = columns.find((col) => typeof firstRow[col] === 'string') || columns[0];

  return (
    <div style={{ fontFamily: 'system-ui, sans-serif', maxWidth: 1200, margin: '0 auto', padding: 20, color: '#1e293b' }}>
      <header style={{ borderBottom: '2px solid #e2e8f0', paddingBottom: 12, marginBottom: 20 }}>
        <h1 style={{ margin: 0, fontSize: 24, color: '#0f172a' }}>AI-Powered SQL Query Generator & Database Optimizer</h1>
        <p style={{ margin: '4px 0 0', color: '#64748b' }}>Local Ollama (Qwen2.5-Coder) + Spring AI + MySQL EXPLAIN Analyzer</p>
      </header>

      {error && (
        <div style={{ background: '#fee2e2', border: '1px solid #ef4444', color: '#991b1b', padding: 12, borderRadius: 6, marginBottom: 16 }}>
          <strong>Error:</strong> {error}
        </div>
      )}

      <form onSubmit={handleConnect} style={{ display: 'flex', gap: 10, flexWrap: 'wrap', background: '#f8fafc', padding: 16, borderRadius: 8, border: '1px solid #cbd5e1', marginBottom: 20 }}>
        <input value={host} onChange={(e) => setHost(e.target.value)} placeholder="Host" style={inputStyle} />
        <input value={port} onChange={(e) => setPort(e.target.value)} placeholder="Port" style={{ ...inputStyle, width: 70 }} />
        <input value={dbName} onChange={(e) => setDbName(e.target.value)} placeholder="Database Name" style={inputStyle} />
        <input value={username} onChange={(e) => setUsername(e.target.value)} placeholder="Username" style={inputStyle} />
        <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="MySQL Password" style={inputStyle} />
        <button type="submit" disabled={loading} style={btnPrimary}>
          {schema ? 'Reconnect MySQL' : 'Connect MySQL'}
        </button>
      </form>

      {schema && (
        <div style={{ display: 'grid', gridTemplateColumns: '260px 1fr', gap: 20 }}>
          <aside style={{ background: '#f8fafc', padding: 16, borderRadius: 8, border: '1px solid #cbd5e1', height: 'fit-content' }}>
            <h3 style={{ marginTop: 0, fontSize: 16 }}>Database Schema ({dbName})</h3>
            <button onClick={handleAuditSchema} disabled={loading} style={{ ...btnPrimary, width: '100%', marginBottom: 12, background: '#0f766e' }}>
  Audit Full Schema
</button>
{schemaIssues && (
  <div style={{ background: '#fffbeb', border: '1px solid #f59e0b', padding: 10, borderRadius: 6, marginBottom: 12, fontSize: 12 }}>
    <strong>Schema Health: {schemaIssues.length} issues found</strong>
    {schemaIssues.map((item, idx) => (
      <div key={idx} style={{ marginTop: 8, borderTop: '1px solid #fde68a', paddingTop: 6 }}>
        <span style={{ fontWeight: 700, color: '#b45309' }}>[{item.severity}] {item.table}</span>
        <p style={{ margin: '2px 0' }}>{item.issue}</p>
        <code style={{ display: 'block', background: '#fef3c7', padding: 4, fontSize: 11 }}>{item.fix}</code>
      </div>
    ))}
  </div>
)}

            {Object.entries(schema).map(([table, cols]) => (
              <div key={table} style={{ marginBottom: 12 }}>
                <strong style={{ color: '#2563eb', fontSize: 14 }}>{table}</strong>
                <ul style={{ margin: '4px 0 0 16px', padding: 0, fontSize: 12, color: '#475569' }}>
                  {cols.map((c) => <li key={c}>{c}</li>)}
                </ul>
              </div>
            ))}
          </aside>

          <main>
            <div style={{ background: '#ffffff', padding: 16, borderRadius: 8, border: '1px solid #cbd5e1', marginBottom: 16 }}>
              <label style={{ display: 'block', fontWeight: 600, marginBottom: 8 }}>Ask a question in plain English:</label>
              <div style={{ display: 'flex', gap: 10 }}>
                <input
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  placeholder="e.g., Find the top 3 customers by total spending"
                  style={{ ...inputStyle, flex: 1 }}
                />
                <button onClick={() => handleAskAi(false)} disabled={loading} style={btnPrimary}>
                  {loading ? 'Thinking...' : 'Generate & Run SQL'}
                </button>
              </div>
            </div>

            {generatedSql && (
              <div style={{ background: '#0f172a', color: '#f8fafc', padding: 16, borderRadius: 8, marginBottom: 16 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                  <span style={{ fontSize: 13, color: '#94a3b8' }}>Validated Read-Only SQL (Editable):</span>
                  <button onClick={() => handleAskAi(true)} disabled={loading} style={{ ...btnPrimary, padding: '4px 12px', fontSize: 12 }}>
                    Re-Run Edited SQL
                  </button>
                </div>
                <textarea
                  value={generatedSql}
                  onChange={(e) => setGeneratedSql(e.target.value)}
                  rows={3}
                  style={{ width: '100%', background: '#1e293b', color: '#38bdf8', border: '1px solid #334155', borderRadius: 4, padding: 8, fontFamily: 'monospace', fontSize: 14 }}
                />
              </div>
            )}

            {generatedSql && (
              <div style={{ border: '1px solid #cbd5e1', borderRadius: 8, overflow: 'hidden' }}>
                <div style={{ display: 'flex', background: '#f1f5f9', borderBottom: '1px solid #cbd5e1' }}>
                  <button onClick={() => setActiveTab('table')} style={tabStyle(activeTab === 'table')}>Results Table ({rows.length})</button>
                  <button onClick={() => setActiveTab('chart')} style={tabStyle(activeTab === 'chart')}>Chart Visualization</button>
                  <button onClick={() => setActiveTab('optimize')} style={tabStyle(activeTab === 'optimize')}>
                    EXPLAIN & Index Advisor ({optimization?.bottlenecks?.length || 0} alerts)
                  </button>
                </div>

                <div style={{ padding: 16 }}>
                  {activeTab === 'table' && (
                    rows.length > 0 ? (
                      <div style={{ overflowX: 'auto' }}>
                        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 14 }}>
                          <thead>
                            <tr style={{ background: '#f8fafc', textAlign: 'left' }}>
                              {columns.map((c) => <th key={c} style={{ padding: 8, borderBottom: '2px solid #cbd5e1' }}>{c}</th>)}
                            </tr>
                          </thead>
                          <tbody>
                            {rows.map((row, idx) => (
                              <tr key={idx} style={{ borderBottom: '1px solid #e2e8f0' }}>
                                {columns.map((c) => <td key={c} style={{ padding: 8 }}>{String(row[c])}</td>)}
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    ) : <p>Query executed successfully, returned 0 rows.</p>
                  )}

                  {activeTab === 'chart' && (
                    numericCol ? (
                      <div style={{ height: 320 }}>
                        <ResponsiveContainer width="100%" height="100%">
                          <BarChart data={rows}>
                            <CartesianGrid strokeDasharray="3 3" />
                            <XAxis dataKey={labelCol} />
                            <YAxis />
                            <Tooltip />
                            <Bar dataKey={numericCol} fill="#2563eb" radius={[4, 4, 0, 0]} />
                          </BarChart>
                        </ResponsiveContainer>
                      </div>
                    ) : <p>No numeric column found in the query result to plot a chart.</p>
                  )}

                  {activeTab === 'optimize' && optimization && (
                    <div>
                      <h4 style={{ marginTop: 0 }}>Detected Bottlenecks:</h4>
                      {optimization.bottlenecks.length > 0 ? (
                        <ul>
                          {optimization.bottlenecks.map((b: string, i: number) => <li key={i} style={{ color: '#b91c1c' }}>{b}</li>)}
                        </ul>
                      ) : <p style={{ color: '#15803d' }}>No full table scans detected.</p>}

                      <h4>Recommended Indexes:</h4>
                      {optimization.indexRecommendations.map((rec: string, i: number) => (
                        <div key={i} style={{ background: '#f1f5f9', padding: 8, borderRadius: 4, marginBottom: 8, fontFamily: 'monospace', fontSize: 14 }}>
                          {rec}
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            )}
          </main>
        </div>
      )}
    </div>
  );
}

const inputStyle: React.CSSProperties = {
  padding: '8px 12px',
  border: '1px solid #cbd5e1',
  borderRadius: 4,
  fontSize: 14,
};

const btnPrimary: React.CSSProperties = {
  background: '#2563eb',
  color: '#ffffff',
  border: 'none',
  padding: '8px 16px',
  borderRadius: 4,
  cursor: 'pointer',
};

const tabStyle = (active: boolean): React.CSSProperties => ({
  flex: 1,
  padding: '8px 0',
  textAlign: 'center',
  cursor: 'pointer',
  background: active ? '#ffffff' : '#f1f5f9',
  borderBottom: active ? '2px solid #2563eb' : '1px solid #cbd5e1',
  fontWeight: active ? 600 : 400
});