import { useState } from 'react';
import {
  AlertTriangle,
  BookOpen,
  Boxes,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Cpu,
  Download,
  ExternalLink,
  FileCode2,
  GitBranch,
  Layers,
  ShieldCheck,
  Terminal,
} from 'lucide-react';
import {
  COMPATIBILITY_MATRIX,
  FAQS,
  PIPELINE_STAGES,
  PRESET_PROFILES,
  REPO_URL,
  SUPPORTED_FORMATS,
} from './data/siteData';

function statusPillClass(status: string): string {
  switch (status) {
    case 'Documented':
    case 'First-Class':
      return 'pill pill-lime';
    case 'Supported':
    case 'Archive':
      return 'pill pill-cyan';
    case 'Experimental':
      return 'pill pill-amber';
    case 'Known issue reported':
      return 'pill pill-red';
    default:
      return 'pill';
  }
}

export function App() {
  const [activeStageId, setActiveStageId] = useState(PIPELINE_STAGES[0].id);
  const [activePresetId, setActivePresetId] = useState<'3d' | '4d' | '8d'>('3d');
  const [platformFilter, setPlatformFilter] = useState<'All' | 'Android' | 'All Bedrock'>('All');
  const [openFaqIndex, setOpenFaqIndex] = useState<number | null>(0);

  const activeStage =
    PIPELINE_STAGES.find((stage) => stage.id === activeStageId) ?? PIPELINE_STAGES[0];
  const activePreset =
    PRESET_PROFILES.find((preset) => preset.id === activePresetId) ?? PRESET_PROFILES[0];

  const filteredCompat =
    platformFilter === 'All'
      ? COMPATIBILITY_MATRIX
      : COMPATIBILITY_MATRIX.filter((item) => item.platform === platformFilter);

  return (
    <div>
      <header className="topbar">
        <div className="container topbar-inner">
          <a href="#top" className="brand-link">
            <img src="./mineskin-icon.png" alt="MineSkin 4D icon" />
            <span>MineSkin 4D</span>
          </a>
          <nav className="nav-links" aria-label="Primary navigation">
            <a href="#features">Workflow</a>
            <a href="#formats">Formats & Routes</a>
            <a href="#compatibility">Compatibility</a>
            <a href="#releases">Build & Releases</a>
            <a href="#faq">FAQ</a>
          </nav>
          <a
            href={REPO_URL}
            className="btn btn-secondary"
            target="_blank"
            rel="noreferrer"
          >
            <GitBranch size={16} />
            <span>GitHub</span>
          </a>
        </div>
      </header>

      <main id="top">
        {/* 1. Hero Section */}
        <section className="hero">
          <div className="container">
            <div className="hero-badge-row">
              <span className="pill pill-violet">Native Kotlin + Jetpack Compose</span>
              <span className="pill pill-cyan">Offline-First Local Processing</span>
              <span className="pill pill-amber">Independent Third-Party Tool</span>
            </div>

            <img
              src="./mineskin-icon.png"
              alt="MineSkin 4D emblem"
              className="hero-icon"
            />

            <h1>
              <span className="gradient-text">Prep, Rig & Convert 3D Avatars</span>
              <br />
              for Minecraft Bedrock
            </h1>
            <p className="hero-subtitle">
              Import user-provided GLB, OBJ, Bedrock JSON, or Blockbench models on Android. Split
              single-mesh figures into real articulated limbs, map humanoid bones, bake RGBA atlases,
              and export verified packages with zero cache-hacking or hidden restrictions.
            </p>

            <div className="hero-actions">
              <a
                href={`${REPO_URL}/releases`}
                className="btn btn-primary"
                target="_blank"
                rel="noreferrer"
              >
                <Download size={18} />
                <span>Download for Android (GitHub Releases)</span>
              </a>
              <a
                href={REPO_URL}
                className="btn btn-secondary"
                target="_blank"
                rel="noreferrer"
              >
                <GitBranch size={18} />
                <span>View Source on GitHub</span>
              </a>
            </div>

            <div className="hero-banner-frame">
              <img
                src="./hero-banner.jpg"
                alt="MineSkin 4D dark studio voxelization concept artwork"
              />
              <div className="hero-banner-caption">
                <span>
                  Original MineSkin 4D studio banner artwork (`assets/branding/hero_banner.jpg`).
                  Internal 3D preview uses OpenGL ES 2.0 and is never represented as the Minecraft
                  game engine.
                </span>
                <span className="mono">minSdk 24 • targetSdk 36</span>
              </div>
            </div>
          </div>
        </section>

        {/* 2. Feature Overview */}
        <section id="features" className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">7-Stage Creator Workflow</div>
              <h2>Built for real 3D mesh surgery on a phone</h2>
              <p>
                Many imported mascot or avatar meshes arrive fused into one object. MineSkin 4D
                provides deterministic triangle segmentation, bone mapping, and cube-based Bedrock
                geometry generation inside a testable pure-Kotlin <code>:core</code> engine.
              </p>
            </div>

            <div className="grid grid-3">
              {PIPELINE_STAGES.map((stage) => {
                const isSelected = stage.id === activeStage.id;
                return (
                  <button
                    key={stage.id}
                    type="button"
                    onClick={() => setActiveStageId(stage.id)}
                    className={`card card-interactive ${isSelected ? 'active' : ''}`}
                  >
                    <span className="step-chip">STAGE {stage.step}</span>
                    <h3>{stage.title}</h3>
                    <p>{stage.summary}</p>
                  </button>
                );
              })}
            </div>

            {/* 3. Interactive Workflow / Architecture Detail */}
            <div className="detail-panel" aria-live="polite">
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.75rem' }}>
                <h3>
                  Stage {activeStage.step}: {activeStage.title}
                </h3>
                <span className="pill pill-cyan">
                  <Cpu size={14} /> Shared Kotlin `:core` Pipeline
                </span>
              </div>
              <ul className="detail-list">
                {activeStage.details.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
            </div>
          </div>
        </section>

        {/* Interactive Presets */}
        <section className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">Conversion Profiles</div>
              <h2>Explicit “3D”, “4D”, and “8D” complexity presets</h2>
              <p>
                In MineSkin 4D, <strong>3D / 4D / 8D</strong> are explicit voxelization and texture
                budgets—never official Mojang file formats or guarantees of in-game custom geometry.
              </p>
            </div>

            <div className="tab-row" role="tablist" aria-label="Complexity presets">
              {PRESET_PROFILES.map((preset) => (
                <button
                  key={preset.id}
                  type="button"
                  role="tab"
                  aria-selected={preset.id === activePresetId}
                  onClick={() => setActivePresetId(preset.id)}
                  className={`tab-btn ${preset.id === activePresetId ? 'active' : ''}`}
                >
                  {preset.label}
                </button>
              ))}
            </div>

            <div className="card">
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.75rem' }}>
                <div>
                  <h3>{activePreset.label}</h3>
                  <p style={{ marginTop: '0.25rem' }}>{activePreset.disclaimer}</p>
                </div>
                <span className="pill pill-violet">{activePreset.badge}</span>
              </div>

              <div className="spec-grid">
                <div className="spec-box">
                  <span className="spec-label">Voxel Resolution</span>
                  <span className="spec-value">{activePreset.voxelGrid}</span>
                </div>
                <div className="spec-box">
                  <span className="spec-label">Greedy Cuboid Budget</span>
                  <span className="spec-value">{activePreset.maxCubes}</span>
                </div>
                <div className="spec-box">
                  <span className="spec-label">Texture Target</span>
                  <span className="spec-value">{activePreset.textureLimit}</span>
                </div>
                <div className="spec-box">
                  <span className="spec-label">Deprecated poly_mesh</span>
                  <span className="spec-value">{activePreset.polyMeshDefault}</span>
                </div>
              </div>

              <p style={{ marginTop: '1rem' }}>
                <strong>Recommended for:</strong> {activePreset.bestFor}
              </p>

              {activePreset.warning && (
                <div className="callout-warn">
                  <AlertTriangle size={16} style={{ verticalAlign: 'text-bottom', marginRight: '0.45rem' }} />
                  {activePreset.warning}
                </div>
              )}
            </div>
          </div>
        </section>

        {/* 4. Supported Formats & Export Routes */}
        <section id="formats" className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">Formats & Export Routes</div>
              <h2>Truthful import parsers and package outputs</h2>
              <p>
                Only parsers with real, tested implementations are listed. Route A (Standard Skin
                Pack) never mislabels custom geometry; Route B is strictly flagged EXPERIMENTAL.
              </p>
            </div>

            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Format / Export Route</th>
                    <th>Extensions</th>
                    <th>Flow</th>
                    <th>Status</th>
                    <th>Technical Notes</th>
                  </tr>
                </thead>
                <tbody>
                  {SUPPORTED_FORMATS.map((row) => (
                    <tr key={row.format}>
                      <td style={{ color: 'var(--text)', fontWeight: 600 }}>{row.format}</td>
                      <td className="mono">{row.extensions}</td>
                      <td>{row.direction}</td>
                      <td>
                        <span className={statusPillClass(row.status)}>{row.status}</span>
                      </td>
                      <td>{row.notes}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </section>

        {/* 5. Compatibility Center Preview */}
        <section id="compatibility" className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">Compatibility Center • Checked 10 December 2026</div>
              <h2>Version-aware checks without guesswork</h2>
              <p>
                Users pick their actual installed Minecraft Bedrock version and platform manually.
                Documentation status is kept distinct from real device verification.
              </p>
            </div>

            <div className="tab-row">
              {(['All', 'Android', 'All Bedrock'] as const).map((filter) => (
                <button
                  key={filter}
                  type="button"
                  onClick={() => setPlatformFilter(filter)}
                  className={`tab-btn ${platformFilter === filter ? 'active' : ''}`}
                >
                  {filter}
                </button>
              ))}
            </div>

            <div className="grid grid-3">
              {filteredCompat.map((entry) => (
                <article key={entry.version} className="card">
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: '0.5rem', flexWrap: 'wrap' }}>
                    <h3>{entry.version}</h3>
                    <span className="pill">{entry.platform}</span>
                  </div>
                  <p className="mono" style={{ fontSize: '0.78rem', marginTop: '0.3rem' }}>
                    {entry.aliases}
                  </p>
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.45rem', marginTop: '0.85rem' }}>
                    <span className={statusPillClass(entry.standardSkinStatus)}>
                      Skin Pack: {entry.standardSkinStatus}
                    </span>
                    <span className={statusPillClass(entry.playerOverrideStatus)}>
                      Player Override: {entry.playerOverrideStatus}
                    </span>
                  </div>
                  <p style={{ marginTop: '0.85rem' }}>{entry.notes}</p>
                  <p style={{ marginTop: '0.75rem', fontSize: '0.82rem' }}>
                    <a
                      href={entry.sourceUrl}
                      target="_blank"
                      rel="noreferrer"
                      style={{ color: 'var(--cyan)', display: 'inline-flex', alignItems: 'center', gap: '0.3rem' }}
                    >
                      <span>{entry.sourceLabel}</span>
                      <ExternalLink size={13} />
                    </a>
                    <span style={{ display: 'block', marginTop: '0.2rem' }}>
                      Last checked: {entry.checkedDate}
                    </span>
                  </p>
                </article>
              ))}
            </div>
          </div>
        </section>

        {/* 6 & 7. Architecture & Honest Releases */}
        <section id="releases" className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">Architecture & Builds</div>
              <h2>Modular Kotlin architecture & reproducible CI builds</h2>
              <p>
                MineSkin 4D separates pure geometry conversion (<code>:core</code>) from the native
                Android Material 3 Expressive studio (<code>:app</code>) and an optional Compose/JVM
                desktop utility (<code>:desktop</code>).
              </p>
            </div>

            <div className="grid grid-2">
              <div className="card">
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.55rem', marginBottom: '0.6rem' }}>
                  <Layers size={20} color="#9d6cff" />
                  <h3>Shared Core & Build Commands</h3>
                </div>
                <p>
                  No fake download counts or placeholder binaries are hosted here. Download the
                  latest CI debug APK from{' '}
                  <a
                    href={`${REPO_URL}/actions/workflows/android-ci.yml`}
                    target="_blank"
                    rel="noreferrer"
                    style={{ color: 'var(--cyan)', textDecoration: 'underline' }}
                  >
                    Actions → Android CI → Artifacts
                  </a>
                  , or trigger/tag a release via <code>.github/workflows/release.yml</code> to
                  publish APKs and Windows bundles directly on{' '}
                  <a
                    href={`${REPO_URL}/releases`}
                    target="_blank"
                    rel="noreferrer"
                    style={{ color: 'var(--cyan)', textDecoration: 'underline' }}
                  >
                    GitHub Releases
                  </a>
                  .
                </p>
                <pre className="code-box">
{`# Core unit & integration tests (13 tests)
./gradlew :core:test

# Android unit + Robolectric Compose CUJ tests
./gradlew :app:testDebugUnitTest

# Android debug APK
./gradlew :app:assembleDebug`}
                </pre>
              </div>

              <div className="card">
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.55rem', marginBottom: '0.6rem' }}>
                  <Terminal size={20} color="#38bdf8" />
                  <h3>Optional Windows Desktop Target</h3>
                </div>
                <p>
                  A JVM desktop entry point in <code>desktop/</code> reuses the shared{' '}
                  <code>:core</code> importers, greedy-merge converter, validator, and packager.
                  Windows executables are built via <code>jpackage</code> on GitHub Actions
                  <code>windows-latest</code> runners—never faked on Linux.
                </p>
                <pre className="code-box">
{`# Run shared desktop converter tool on JVM
./gradlew -PincludeDesktop=true :desktop:run

# GitHub Actions Windows package workflow
.github/workflows/desktop-windows.yml`}
                </pre>
              </div>
            </div>
          </div>
        </section>

        {/* 8. Documentation & Guides */}
        <section className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">Documentation</div>
              <h2>Technical references included in the repository</h2>
              <p>Every subsystem is documented alongside its implementation under <code>docs/</code>.</p>
            </div>

            <div className="grid grid-3">
              {[
                ['ARCHITECTURE.md', 'Layered Clean/MVVM architecture, data flow, and module contracts.', FileCode2],
                ['GEOMETRY_PIPELINE.md', 'Voxelization, 3D greedy cuboid merging, and Bedrock UV packing.', Boxes],
                ['SUPPORTED_FORMATS.md', 'Exact GLB/OBJ/Bedrock/Blockbench import and A/B/C export specs.', CheckCircle2],
                ['COMPATIBILITY.md', '26.70, 26.66 / MCPE-244786 notes and validation methodology.', AlertTriangle],
                ['ANDROID_STORAGE.md', 'SAF scoped access, atomic .tmp/.bak persistence, zero broad permissions.', ShieldCheck],
                ['PRIVACY.md & TESTING.md', 'Offline-only processing guarantees and automated test plan.', BookOpen],
              ].map(([title, desc, Icon]) => (
                <a
                  key={title as string}
                  href={`${REPO_URL}/tree/main/docs`}
                  target="_blank"
                  rel="noreferrer"
                  className="card"
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.55rem', marginBottom: '0.45rem' }}>
                    <Icon size={18} color="#a3e635" />
                    <h3 className="mono" style={{ fontSize: '0.98rem' }}>{title as string}</h3>
                  </div>
                  <p>{desc as string}</p>
                </a>
              ))}
            </div>
          </div>
        </section>

        {/* 9. FAQ */}
        <section id="faq" className="section">
          <div className="container">
            <div className="section-header">
              <div className="section-eyebrow">FAQ & Troubleshooting</div>
              <h2>Common questions about Bedrock player geometry</h2>
            </div>

            <div style={{ display: 'grid', gap: '0.85rem' }}>
              {FAQS.map((item, idx) => {
                const isOpen = openFaqIndex === idx;
                return (
                  <div key={item.question} className="faq-item">
                    <button
                      type="button"
                      className="faq-trigger"
                      aria-expanded={isOpen}
                      onClick={() => setOpenFaqIndex(isOpen ? null : idx)}
                    >
                      <span>{item.question}</span>
                      {isOpen ? <ChevronUp size={18} /> : <ChevronDown size={18} />}
                    </button>
                    {isOpen && <div className="faq-body">{item.answer}</div>}
                  </div>
                );
              })}
            </div>
          </div>
        </section>
      </main>

      {/* 10. Privacy, Disclaimer & Footer */}
      <footer className="footer">
        <div className="container footer-grid">
          <div>
            <strong style={{ color: 'var(--text)', fontFamily: 'Space Grotesk, sans-serif' }}>
              MineSkin 4D
            </strong>
            <p style={{ marginTop: '0.5rem' }}>
              Independent third-party 3D creator tool released under the MIT License. All model,
              texture, and package processing runs locally on your device with zero telemetry or
              account credential prompts.
            </p>
          </div>
          <div>
            <strong style={{ color: 'var(--text)' }}>Independent Project Disclaimer</strong>
            <p style={{ marginTop: '0.5rem' }}>
              Not made by, endorsed by, or affiliated with Mojang AB, Microsoft Corporation,
              Blockbench, or Roblox Corporation. Users are responsible for ensuring they hold rights
              to any 3D assets they import.
            </p>
          </div>
          <div>
            <strong style={{ color: 'var(--text)' }}>Links</strong>
            <ul className="detail-list" style={{ marginTop: '0.5rem' }}>
              <li>
                <a href={REPO_URL} target="_blank" rel="noreferrer">
                  GitHub Repository
                </a>
              </li>
              <li>
                <a href={`${REPO_URL}/issues`} target="_blank" rel="noreferrer">
                  Report an Issue / Compatibility Update
                </a>
              </li>
              <li>
                <a href={`${REPO_URL}/blob/main/LICENSE`} target="_blank" rel="noreferrer">
                  MIT License
                </a>
              </li>
            </ul>
          </div>
        </div>
      </footer>
    </div>
  );
}

export default App;
