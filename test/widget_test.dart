import 'package:flutter_test/flutter_test.dart';
import 'package:conerzone_movie_recap_studio/app.dart';

void main() {
  testWidgets('ConerZone app starts', (tester) async {
    await tester.pumpWidget(const ConerZoneApp());
    expect(find.byType(ConerZoneApp), findsOneWidget);
  });
}
