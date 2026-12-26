import { useCallback, useEffect, useMemo, useState } from "react";
import {
  ArrowPathIcon,
  ChartBarIcon,
  MapPinIcon,
  PlusIcon,
  XMarkIcon,
} from "@heroicons/react/24/outline";
import toast from "react-hot-toast";
import { marketplaceApi } from "../api/marketplace";
import { farmApi } from "../api/farm";

const today = () => new Date().toISOString().slice(0, 10);
const money = (value) =>
  new Intl.NumberFormat("en-KE", {
    style: "currency",
    currency: "KES",
    maximumFractionDigits: 2,
  }).format(value);

export default function PriceTrackingPage() {
  const [filters, setFilters] = useState({ crop: "", location: "", days: 30 });
  const [applied, setApplied] = useState({ crop: "", location: "", days: 30 });
  const [prices, setPrices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);
  const [saving, setSaving] = useState(false);
  const [form, setForm] = useState({
    cropName: "",
    marketName: "",
    county: "",
    price: "",
    unit: "kg",
    observedAt: today(),
  });

  const loadPrices = useCallback(async (criteria) => {
    setLoading(true);
    try {
      const response = await marketplaceApi.getRecentPrices(criteria);
      setPrices(response.data.data ?? []);
    } catch (error) {
      toast.error(error.response?.data?.message ?? "Could not load produce prices");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    marketplaceApi.getRecentPrices({ crop: "", location: "", days: 30 })
      .then((response) => {
        if (active) setPrices(response.data.data ?? []);
      })
      .catch((error) => {
        if (active) toast.error(error.response?.data?.message ?? "Could not load produce prices");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    farmApi.getMyFarm()
      .then((response) => {
        const location = response.data.data?.location ?? "";
        if (location) {
          if (!active) return;
          setFilters((current) => ({ ...current, location }));
          setApplied((current) => ({ ...current, location }));
          setForm((current) => ({ ...current, county: location }));
          loadPrices({ crop: "", location, days: 30 });
        }
      })
      .catch(() => {});
    return () => { active = false; };
  }, [loadPrices]);

  const summaries = useMemo(() => {
    const byUnit = new Map();
    prices.forEach((item) => {
      const key = `${item.cropName}|${item.unit}`;
      const group = byUnit.get(key) ?? { cropName: item.cropName, unit: item.unit, values: [] };
      group.values.push(Number(item.price));
      byUnit.set(key, group);
    });
    return [...byUnit.values()].map(({ cropName, unit, values }) => ({
      cropName,
      unit,
      latest: values[0],
      average: values.reduce((sum, value) => sum + value, 0) / values.length,
      count: values.length,
    }));
  }, [prices]);

  function handleFilterChange(event) {
    setFilters((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  function handleFormChange(event) {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  async function submitPrice(event) {
    event.preventDefault();
    setSaving(true);
    try {
      await marketplaceApi.recordPrice({ ...form, price: Number(form.price) });
      toast.success("Price observation added");
      setShowForm(false);
      setApplied({ ...filters });
      await loadPrices(filters);
    } catch (error) {
      toast.error(error.response?.data?.message ?? "Could not save this price");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="max-w-6xl mx-auto flex flex-col gap-5">
      <section className="rounded-[16px] bg-forest-900 text-white p-5 sm:p-7">
        <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
          <div>
            <p className="text-xs uppercase tracking-[0.16em] text-forest-200 mb-2">Local market watch</p>
            <h1 className="text-2xl sm:text-3xl font-semibold">Know what produce is selling for nearby</h1>
            <p className="text-sm text-forest-100 mt-2 max-w-2xl">
              Compare recent farmer-reported prices by crop and market. Check the observation date when planning a sale.
            </p>
          </div>
          <button
            onClick={() => setShowForm(true)}
            className="inline-flex items-center justify-center gap-2 rounded-[9px] bg-white text-forest-900 px-4 py-2.5 text-sm font-semibold hover:bg-forest-50"
          >
            <PlusIcon className="w-4 h-4" /> Add a price
          </button>
        </div>
      </section>

      <section className="bg-white border border-border rounded-[14px] p-4 sm:p-5">
        <form
          onSubmit={(event) => {
            event.preventDefault();
            const next = { ...filters };
            setApplied(next);
            loadPrices(next);
          }}
          className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-[1.2fr_1.2fr_0.8fr_auto] gap-3 items-end"
        >
          <label className="text-xs font-medium text-gray-600">
            Crop
            <input name="crop" value={filters.crop} onChange={handleFilterChange} placeholder="e.g. Tomatoes" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-forest-200" />
          </label>
          <label className="text-xs font-medium text-gray-600">
            Nearby market or county
            <input name="location" value={filters.location} onChange={handleFilterChange} placeholder="e.g. Gikomba or Kiambu" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-forest-200" />
          </label>
          <label className="text-xs font-medium text-gray-600">
            Recent period
            <select name="days" value={filters.days} onChange={handleFilterChange} className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm bg-white">
              <option value={7}>Last 7 days</option>
              <option value={30}>Last 30 days</option>
              <option value={90}>Last 90 days</option>
              <option value={365}>Last year</option>
            </select>
          </label>
          <button type="submit" className="rounded-md bg-forest-900 px-5 py-2.5 text-sm font-medium text-white hover:bg-forest-800">Compare prices</button>
        </form>
      </section>

      {summaries.length > 0 && (
        <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {summaries.map((summary) => (
            <div key={summary.unit} className="bg-white border border-[#e5e7eb] rounded-[12px] p-4">
            <p className="text-xs text-gray-500">{summary.cropName} · {summary.count} observations per {summary.unit}</p>
              <div className="grid grid-cols-2 gap-3 mt-3">
                <div><p className="text-[11px] text-gray-400">Most recent</p><p className="text-lg font-semibold text-forest-900">{money(summary.latest)}</p></div>
                <div><p className="text-[11px] text-gray-400">Period average</p><p className="text-lg font-semibold text-gray-800">{money(summary.average)}</p></div>
              </div>
            </div>
          ))}
        </section>
      )}

      <section className="bg-white border border-[#e5e7eb] rounded-[14px] overflow-hidden">
        <div className="px-4 sm:px-5 py-4 border-b border-[#f0efec] flex items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold text-gray-900">Recent price observations</h2>
            <p className="text-xs text-gray-400 mt-1">Prices are submitted by users and shown with their observation date.</p>
          </div>
          <button onClick={() => loadPrices(applied)} className="p-2 rounded-[8px] text-gray-500 hover:bg-gray-50" aria-label="Refresh prices"><ArrowPathIcon className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} /></button>
        </div>
        {loading ? (
          <div className="p-12 text-center text-sm text-gray-400">Loading recent prices...</div>
        ) : prices.length === 0 ? (
          <div className="p-10 sm:p-14 text-center">
            <ChartBarIcon className="w-9 h-9 text-forest-300 mx-auto mb-3" />
            <p className="text-sm font-medium text-gray-700">No prices found for this search</p>
            <p className="text-xs text-gray-400 mt-1">Try a wider area or period, or add a recent observation.</p>
          </div>
        ) : (
          <div className="divide-y divide-[#f0efec]">
            {prices.map((item) => (
              <article key={item.id} className="px-4 sm:px-5 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-gray-900">{item.cropName}</p>
                  <p className="text-xs text-gray-500 mt-1 flex items-center gap-1"><MapPinIcon className="w-3.5 h-3.5" /> {item.marketName}, {item.county}</p>
                </div>
                <div className="flex items-center justify-between sm:justify-end gap-8">
                  <p className="text-sm font-semibold text-forest-900">{money(item.price)} <span className="text-xs font-normal text-gray-500">/ {item.unit}</span></p>
                  <p className="text-xs text-gray-400 min-w-24 text-right">{new Date(`${item.observedAt}T00:00:00`).toLocaleDateString("en-KE", { day: "numeric", month: "short", year: "numeric" })}</p>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      {showForm && (
        <div className="fixed inset-0 z-50 bg-black/40 px-4 flex items-center justify-center" onClick={() => setShowForm(false)}>
          <form onSubmit={submitPrice} onClick={(event) => event.stopPropagation()} className="bg-white w-full max-w-lg rounded-[16px] shadow-xl p-5 sm:p-6 flex flex-col gap-4">
            <div className="flex justify-between items-start">
              <div><h2 className="text-lg font-semibold text-gray-900">Add a market price</h2><p className="text-xs text-gray-500 mt-1">Enter a price you recently observed at a market.</p></div>
              <button type="button" onClick={() => setShowForm(false)} className="p-1 text-gray-400 hover:text-gray-700" aria-label="Close"><XMarkIcon className="w-5 h-5" /></button>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-xs font-medium text-gray-600">Crop<input required name="cropName" value={form.cropName} onChange={handleFormChange} placeholder="Tomatoes" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm" /></label>
              <label className="text-xs font-medium text-gray-600">Market<input required name="marketName" value={form.marketName} onChange={handleFormChange} placeholder="Market name" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm" /></label>
              <label className="text-xs font-medium text-gray-600">County / area<input required name="county" value={form.county} onChange={handleFormChange} placeholder="County or town" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm" /></label>
              <div className="grid grid-cols-[1fr_0.8fr] gap-2">
                <label className="text-xs font-medium text-gray-600">Price (KES)<input required min="0.01" step="0.01" type="number" name="price" value={form.price} onChange={handleFormChange} placeholder="0.00" className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm" /></label>
                <label className="text-xs font-medium text-gray-600">Unit<select name="unit" value={form.unit} onChange={handleFormChange} className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm bg-white"><option value="kg">kg</option><option value="bag">bag</option><option value="crate">crate</option><option value="piece">piece</option><option value="litre">litre</option></select></label>
              </div>
              <label className="text-xs font-medium text-gray-600">Date observed<input required max={today()} type="date" name="observedAt" value={form.observedAt} onChange={handleFormChange} className="mt-1.5 w-full rounded-[8px] border border-gray-200 px-3 py-2.5 text-sm" /></label>
            </div>
            <button disabled={saving} type="submit" className="mt-1 rounded-[8px] bg-forest-900 py-2.5 text-sm font-medium text-white hover:bg-forest-800 disabled:opacity-50">{saving ? "Saving..." : "Save observation"}</button>
          </form>
        </div>
      )}
    </div>
  );
}
