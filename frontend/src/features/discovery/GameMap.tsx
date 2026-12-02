import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'
import { copy } from '../../copy/en'
import type { Point } from '../../lib/distance'
import type { VenueGroup } from './mapGroups'

const t = copy.discovery

// OpenStreetMap standard tiles (owner 2026-12-02, OD-31): attribution always visible, only the tiles in view (no
// prefetch, no offline), and the tile images send our origin as Referer, which the OSM tile policy requires. The rest
// of the app keeps <meta name="referrer" content="no-referrer"> (password reset, OWASP).
const TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
// Start view without points: Ho Chi Minh City centre at city zoom (implement.md, map defaults).
const CITY_CENTRE: L.LatLngTuple = [10.7769, 106.7009]
const CITY_ZOOM = 12
const SINGLE_POINT_ZOOM = 15

const MARKER_CLASS =
  'flex h-11 w-11 items-center justify-center rounded-full border-ink bg-action text-base font-black text-white shadow-md'

function markerIcon(count: number, selected: boolean): L.DivIcon {
  // Selected = bigger with a thick ink ring (shape and size, not colour alone).
  const ring = selected ? 'border-4 scale-125' : 'border-2'
  return L.divIcon({
    className: '',
    html: `<span class="${MARKER_CLASS} ${ring}" aria-hidden="true">${count}</span>`,
    iconSize: [44, 44],
    iconAnchor: [22, 22],
  })
}

const HERE_ICON = L.divIcon({
  className: '',
  html: `<span class="flex items-center gap-1.5 whitespace-nowrap"><span class="block h-4 w-4 rounded-full border-2 border-white bg-ink shadow-md"></span><span class="rounded-md bg-surface px-1.5 text-sm font-bold text-ink shadow">${t.youAreHere}</span></span>`,
  iconSize: [16, 16],
  iconAnchor: [8, 8],
})

// The map of the Find a game page (Game map design section 7): one point per venue; choosing a point calls
// onSelect. The map fits the points whenever the games change, and never moves to the visitor's position
// (design D-4): the "You are here" dot is only drawn where it is.
export default function GameMap({
  groups,
  fitGroups,
  here,
  selectedKey,
  onSelect,
}: {
  groups: VenueGroup[]
  // All points of the server answer, before the local distance filter: the view fits these, never `groups`.
  fitGroups: VenueGroup[]
  here: Point | null
  selectedKey: string | null
  onSelect: (key: string) => void
}) {
  const containerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<L.Map | null>(null)
  const pointsRef = useRef<L.LayerGroup | null>(null)
  const hereRef = useRef<L.LayerGroup | null>(null)
  const markersRef = useRef(new Map<string, L.Marker>())
  const onSelectRef = useRef(onSelect)
  const lastSelectedRef = useRef<string | null>(null)

  useEffect(() => {
    onSelectRef.current = onSelect
  }, [onSelect])

  // Create the map once; remove it on unmount.
  useEffect(() => {
    const container = containerRef.current
    if (!container) return
    const map = L.map(container, { scrollWheelZoom: false }).setView(
      CITY_CENTRE,
      CITY_ZOOM,
    )
    L.tileLayer(TILE_URL, {
      maxZoom: 19,
      attribution: ATTRIBUTION,
      referrerPolicy: 'strict-origin-when-cross-origin',
    }).addTo(map)
    // The wheel zooms only after the visitor chose the map, so the page still scrolls past it.
    map.on('focus click', () => map.scrollWheelZoom.enable())
    map.on('blur', () => map.scrollWheelZoom.disable())
    container.addEventListener('mouseleave', () =>
      map.scrollWheelZoom.disable(),
    )
    // Only the approved OpenStreetMap credit, without Leaflet's default "Leaflet" prefix (owner 2026-12-02).
    map.attributionControl.setPrefix(false)
    pointsRef.current = L.layerGroup().addTo(map)
    hereRef.current = L.layerGroup().addTo(map)
    mapRef.current = map
    const markers = markersRef.current
    return () => {
      map.remove()
      mapRef.current = null
      pointsRef.current = null
      hereRef.current = null
      markers.clear()
    }
  }, [])

  // Points: rebuilt when the games change.
  useEffect(() => {
    const map = mapRef.current
    const layer = pointsRef.current
    if (!map || !layer) return
    layer.clearLayers()
    markersRef.current.clear()
    for (const group of groups) {
      const label = t.markerLabel(group.venue.name, group.games.length)
      const marker = L.marker([group.venue.latitude, group.venue.longitude], {
        icon: markerIcon(group.games.length, false),
        keyboard: true,
        title: label,
      })
      marker.on('click', () => onSelectRef.current(group.key))
      marker.addTo(layer)
      const element = marker.getElement()
      if (element) {
        element.setAttribute('aria-label', label)
        element.addEventListener('keydown', (event) => {
          if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault()
            onSelectRef.current(group.key)
          }
        })
      }
      markersRef.current.set(group.key, marker)
    }
  }, [groups])

  // The view fits the points of the server answer (`fitGroups`, built without the visitor's position), and only when
  // that set of points changes. The distance filter and the sort by distance change `groups` only, so the
  // location never moves or zooms the map and the tile server never sees the area around the visitor (design D-4).
  const pointsKey = fitGroups
    .map((g) => g.key)
    .sort()
    .join('|')
  const fitRef = useRef(fitGroups)
  useEffect(() => {
    fitRef.current = fitGroups
  }, [fitGroups])
  useEffect(() => {
    const map = mapRef.current
    if (!map) return
    const groups = fitRef.current
    if (groups.length === 0) {
      map.setView(CITY_CENTRE, CITY_ZOOM)
    } else if (groups.length === 1) {
      const venue = groups[0].venue
      map.setView([venue.latitude, venue.longitude], SINGLE_POINT_ZOOM)
    } else {
      map.fitBounds(
        L.latLngBounds(
          groups.map((g) => [g.venue.latitude, g.venue.longitude]),
        ),
        { padding: [40, 40] },
      )
    }
  }, [pointsKey])

  // Selected point: bigger with a thick ring; closing the panel gives the focus back to its point.
  useEffect(() => {
    for (const [key, marker] of markersRef.current) {
      const group = groups.find((g) => g.key === key)
      if (!group) continue
      marker.setIcon(markerIcon(group.games.length, key === selectedKey))
      const element = marker.getElement()
      if (element) {
        element.setAttribute(
          'aria-label',
          t.markerLabel(group.venue.name, group.games.length),
        )
        element.setAttribute('aria-pressed', String(key === selectedKey))
      }
    }
    const last = lastSelectedRef.current
    if (last !== null && selectedKey === null) {
      markersRef.current.get(last)?.getElement()?.focus()
    }
    lastSelectedRef.current = selectedKey
  }, [groups, selectedKey])

  // "You are here": drawn at the position, without moving or zooming the map (design D-4).
  useEffect(() => {
    const layer = hereRef.current
    if (!layer) return
    layer.clearLayers()
    if (here) {
      L.marker([here.latitude, here.longitude], {
        icon: HERE_ICON,
        keyboard: false,
        interactive: false,
      }).addTo(layer)
    }
  }, [here])

  return (
    <div
      ref={containerRef}
      role="region"
      aria-label={t.viewMap}
      className="z-0 h-[45dvh] min-h-72 w-full overflow-hidden rounded-[20px] border-2 border-ink/55 bg-disabled focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action md:h-[560px]"
    />
  )
}
