# plate-scanner

An Android app for personal use that photographs a license plate, reads it on
the phone, and shows that plate's New York City parking and camera violations.

**Status:** planning. There is no app code yet.

## How it will work

1. Take a photo of a plate, pick an existing photo, or type the plate.
2. Confirm or correct the plate and state.
3. See the total violations, amount due, a breakdown by type, and each ticket.

Plate recognition runs on the device and photos never leave it. Only the
confirmed plate and state are sent, to
[NYC Open Data](https://data.cityofnewyork.us/d/nc67-uf89).

The data covers tickets issued to a vehicle. It does not identify the owner or
who was driving.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
