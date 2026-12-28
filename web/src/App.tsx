import { Route, Routes } from "react-router-dom";
import { Layout } from "./components/Layout";
import { AboutPage } from "./pages/AboutPage";
import { DefensePage } from "./pages/DefensePage";
import { DownloadPage } from "./pages/DownloadPage";
import { ExploitsPage } from "./pages/ExploitsPage";
import { HomePage } from "./pages/HomePage";
import { KillChainPage } from "./pages/KillChainPage";
import { MatrixPage } from "./pages/MatrixPage";
import { NotFoundPage } from "./pages/NotFoundPage";
import { ResearchHubPage } from "./pages/ResearchHubPage";
import { SentinelPage } from "./pages/SentinelPage";
import { SourcesPage } from "./pages/SourcesPage";
import { StudioPage } from "./pages/StudioPage";
import { VendorDetailPage } from "./pages/VendorDetailPage";
import { VendorsPage } from "./pages/VendorsPage";

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/sentinel" element={<SentinelPage />} />
        <Route path="/download" element={<DownloadPage />} />
        <Route path="/research" element={<ResearchHubPage />} />
        <Route path="/research/vendors" element={<VendorsPage />} />
        <Route path="/research/vendors/:id" element={<VendorDetailPage />} />
        <Route path="/research/exploits" element={<ExploitsPage />} />
        <Route path="/research/killchain" element={<KillChainPage />} />
        <Route path="/research/matrix" element={<MatrixPage />} />
        <Route path="/research/sources" element={<SourcesPage />} />
        <Route path="/defense" element={<DefensePage />} />
        <Route path="/studio" element={<StudioPage />} />
        <Route path="/about" element={<AboutPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
